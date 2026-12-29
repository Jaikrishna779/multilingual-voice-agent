/**
 * Continuous Hands-Free Microphone Listener with VAD Silence Endpointing.
 *
 * - Requests microphone permission ONCE per call via getUserMedia and releases tracks on stop/unmount.
 * - Uses a single SpeechRecognition instance (never spawns competing listeners).
 * - Buffers finalized + interim speech segments and submits ONCE after end-of-speech silence (1500 ms).
 * - Pauses recognition cleanly while AI is speaking to eliminate echo/feedback loops.
 * - Safely auto-restarts after browser SpeechRecognition's periodic end events when call is active.
 */

export function isSpeechRecognitionSupported() {
  return typeof window !== 'undefined' && Boolean(window.SpeechRecognition || window.webkitSpeechRecognition)
}

export class AutoVoiceListener {
  constructor({
    onInterim,
    onSpeechStart,
    onFinalUtterance,
    onPermissionChange,
    onError,
    onListeningChange,
    endOfSpeechMs = 1500,
    restartDelayMs = 280,
  } = {}) {
    this.onInterim = onInterim
    this.onSpeechStart = onSpeechStart
    this.onFinalUtterance = onFinalUtterance
    this.onPermissionChange = onPermissionChange
    this.onError = onError
    this.onListeningChange = onListeningChange
    this.endOfSpeechMs = endOfSpeechMs
    this.restartDelayMs = restartDelayMs

    this.recognition = null
    this.mediaStream = null
    this.active = false
    this.paused = false
    this.language = 'en-IN'
    this.bufferParts = []
    this.latestInterim = ''
    this.silenceTimer = null
    this.restartTimer = null
    this.speakingDetected = false
    this.permissionState = 'PROMPT'
  }

  async ensurePermission() {
    if (!isSpeechRecognitionSupported()) {
      this.permissionState = 'UNAVAILABLE'
      this.onPermissionChange?.('UNAVAILABLE')
      return 'UNAVAILABLE'
    }
    if (this.mediaStream && this.mediaStream.active) {
      this.permissionState = 'GRANTED'
      this.onPermissionChange?.('GRANTED')
      return 'GRANTED'
    }
    if (typeof navigator !== 'undefined' && navigator.mediaDevices?.getUserMedia) {
      try {
        this.mediaStream = await navigator.mediaDevices.getUserMedia({
          audio: {
            echoCancellation: true,
            noiseSuppression: true,
            autoGainControl: true,
          },
        })
        this.permissionState = 'GRANTED'
        this.onPermissionChange?.('GRANTED')
        return 'GRANTED'
      } catch (err) {
        const denied = err?.name === 'NotAllowedError' || err?.name === 'PermissionDeniedError'
        this.permissionState = denied ? 'DENIED' : 'UNAVAILABLE'
        this.onPermissionChange?.(this.permissionState)
        this.onError?.(
          denied
            ? 'Microphone permission denied. Enable mic access in your browser or use text input below.'
            : `Microphone unavailable: ${err?.message || err?.name || 'unknown error'}`
        )
        return this.permissionState
      }
    }
    // Fallback if getUserMedia is missing but SpeechRecognition exists
    this.permissionState = 'PROMPT'
    this.onPermissionChange?.('PROMPT')
    return 'PROMPT'
  }

  setLanguage(lang) {
    const next = lang || 'en-IN'
    if (this.language === next) return
    this.language = next
    if (this.active && !this.paused) {
      this._destroyRecognitionOnly()
      this._scheduleRestart(180)
    }
  }

  async start(language = 'en-IN') {
    this.language = language || this.language
    const perm = await this.ensurePermission()
    if (perm === 'DENIED' || perm === 'UNAVAILABLE') {
      this.active = false
      this.onListeningChange?.(false)
      return false
    }
    this.active = true
    this.paused = false
    this._startRecognitionInstance()
    return true
  }

  pause() {
    this.paused = true
    this._clearTimers()
    this._clearUtteranceBuffer()
    this._destroyRecognitionOnly()
    this.onListeningChange?.(false)
  }

  resume(language) {
    if (language) this.language = language
    if (!this.active) {
      this.active = true
    }
    this.paused = false
    this._clearTimers()
    this._clearUtteranceBuffer()
    this._scheduleRestart(this.restartDelayMs)
  }

  stop({ releaseStream = true } = {}) {
    this.active = false
    this.paused = false
    this._clearTimers()
    this._clearUtteranceBuffer()
    this._destroyRecognitionOnly()
    if (releaseStream && this.mediaStream) {
      try {
        this.mediaStream.getTracks().forEach((t) => t.stop())
      } catch {}
      this.mediaStream = null
    }
    this.onListeningChange?.(false)
  }

  _startRecognitionInstance() {
    if (!this.active || this.paused || this.recognition) return
    const SpeechRec = typeof window !== 'undefined' && (window.SpeechRecognition || window.webkitSpeechRecognition)
    if (!SpeechRec) return

    let rec
    try {
      rec = new SpeechRec()
    } catch (err) {
      this.onError?.(`Could not start SpeechRecognition: ${err?.message || 'error'}`)
      return
    }

    rec.lang = this.language
    rec.continuous = true
    rec.interimResults = true
    rec.maxAlternatives = 1

    rec.onstart = () => {
      if (this.recognition !== rec) return
      if (this.permissionState !== 'GRANTED') {
        this.permissionState = 'GRANTED'
        this.onPermissionChange?.('GRANTED')
      }
      this.onListeningChange?.(true)
    }

    rec.onresult = (event) => {
      if (!this.active || this.paused || this.recognition !== rec) return
      let interimText = ''
      let gotSpeech = false

      for (let i = event.resultIndex; i < event.results.length; i += 1) {
        const res = event.results[i]
        const transcript = (res?.[0]?.transcript || '').trim()
        if (!transcript) continue
        gotSpeech = true
        if (res.isFinal) {
          this.bufferParts.push(transcript)
        } else {
          interimText += (interimText ? ' ' : '') + transcript
        }
      }

      if (!gotSpeech) return
      this.latestInterim = interimText
      const combined = [...this.bufferParts, interimText].filter(Boolean).join(' ').trim()
      if (combined) {
        if (!this.speakingDetected) {
          this.speakingDetected = true
          this.onSpeechStart?.()
        }
        this.onInterim?.(combined)
        this._resetSilenceTimer()
      }
    }

    rec.onerror = (event) => {
      if (this.recognition !== rec) return
      const errCode = event?.error
      // Normal lifecycle events — stay quiet and allow clean auto-restart
      if (errCode === 'no-speech' || errCode === 'aborted') {
        return
      }
      if (errCode === 'not-allowed' || errCode === 'service-not-allowed') {
        this.permissionState = 'DENIED'
        this.onPermissionChange?.('DENIED')
        this.active = false
        this.onError?.('Microphone access blocked. Allow microphone permission in browser settings or use text input.')
        this.onListeningChange?.(false)
        return
      }
      if (errCode === 'audio-capture') {
        this.onError?.('No working microphone detected. Check your microphone or continue via text input.')
        return
      }
      this.onError?.(`Speech recognition issue (${errCode}). Continuing to listen...`)
    }

    rec.onend = () => {
      if (this.recognition === rec) {
        this.recognition = null
      }
      this.onListeningChange?.(false)
      if (this.active && !this.paused) {
        this._scheduleRestart(this.restartDelayMs)
      }
    }

    this.recognition = rec
    try {
      rec.start()
    } catch {
      this.recognition = null
      if (this.active && !this.paused) {
        this._scheduleRestart(450)
      }
    }
  }

  _resetSilenceTimer() {
    if (this.silenceTimer) clearTimeout(this.silenceTimer)
    this.silenceTimer = setTimeout(() => {
      this.silenceTimer = null
      this._flushUtterance()
    }, this.endOfSpeechMs)
  }

  _flushUtterance() {
    const complete = [...this.bufferParts, this.latestInterim].filter(Boolean).join(' ').trim()
    this._clearUtteranceBuffer()
    if (complete && this.active && !this.paused) {
      this.onFinalUtterance?.(complete)
    }
  }

  _clearUtteranceBuffer() {
    this.bufferParts = []
    this.latestInterim = ''
    this.speakingDetected = false
    this.onInterim?.('')
  }

  _scheduleRestart(delayMs) {
    if (this.restartTimer) clearTimeout(this.restartTimer)
    this.restartTimer = setTimeout(() => {
      this.restartTimer = null
      if (this.active && !this.paused) {
        this._startRecognitionInstance()
      }
    }, delayMs)
  }

  _destroyRecognitionOnly() {
    const rec = this.recognition
    this.recognition = null
    if (rec) {
      try {
        rec.onstart = null
        rec.onresult = null
        rec.onerror = null
        rec.onend = null
        rec.abort()
      } catch {}
    }
  }

  _clearTimers() {
    if (this.silenceTimer) {
      clearTimeout(this.silenceTimer)
      this.silenceTimer = null
    }
    if (this.restartTimer) {
      clearTimeout(this.restartTimer)
      this.restartTimer = null
    }
  }
}

