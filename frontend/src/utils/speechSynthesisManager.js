/**
 * Multilingual Browser Speech Synthesis Manager
 * - Strictly avoids falling back to an English voice for Telugu (te-IN) or Hindi (hi-IN).
 * - Handles asynchronous speechSynthesis.onvoiceschanged loading.
 * - Splits long responses into sentence chunks so Chrome/Edge do not cut off playback.
 * - Guarantees only ONE AI utterance plays at a time with instant cancellation.
 * - Preserves Telugu/Hindi Unicode characters and punctuation verbatim.
 */

export const LANGUAGE_DEFAULTS = {
  'te-IN': { label: 'Telugu', nativeLabel: 'తెలుగు', rate: 0.9, pitch: 1.0, volume: 1.0, minRate: 0.6, maxRate: 1.3 },
  'en-IN': { label: 'English', nativeLabel: 'English', rate: 0.95, pitch: 1.0, volume: 1.0, minRate: 0.6, maxRate: 1.4 },
  'hi-IN': { label: 'Hindi', nativeLabel: 'हिंदी', rate: 0.9, pitch: 1.0, volume: 1.0, minRate: 0.6, maxRate: 1.3 },
}

export const TELUGU_TEST_SENTENCES = [
  'నమస్కారం. మీకు ABC బ్యాంక్‌కు స్వాగతం.',
  'మీ బ్యాంక్ ఖాతా వివరాలు తెలుసుకోవడానికి దయచేసి ముందుగా ధృవీకరణ పూర్తి చేయండి.',
  'మీ ఖాతాలో ఉన్న బ్యాలెన్స్ వివరాలను తెలియజేయగలను.',
  'మీకు హోమ్ లోన్ గురించి సమాచారం కావాలా?',
  'మీకు ఇంకా ఏమైనా సహాయం కావాలా?',
]

let activeRunId = 0
let activeAudio = null
let activeObjectUrl = null
let cancelTimer = null

export function normalizeLangCode(lang) {
  if (!lang) return 'en-IN'
  const l = String(lang).trim().toLowerCase()
  if (l.startsWith('te') || l.includes('telugu')) return 'te-IN'
  if (l.startsWith('hi') || l.includes('hindi')) return 'hi-IN'
  return 'en-IN'
}

export function isSpeechSynthesisSupported() {
  return typeof window !== 'undefined' && 'speechSynthesis' in window && typeof SpeechSynthesisUtterance !== 'undefined'
}

export function getLoadedVoices() {
  if (!isSpeechSynthesisSupported()) return []
  return window.speechSynthesis.getVoices() || []
}

/**
 * Waits briefly for browsers that populate speechSynthesis.getVoices() asynchronously.
 */
export function waitForVoices(timeoutMs = 1500) {
  return new Promise((resolve) => {
    if (!isSpeechSynthesisSupported()) return resolve([])
    const existing = getLoadedVoices()
    if (existing.length > 0) return resolve(existing)

    let settled = false
    const finish = () => {
      if (settled) return
      settled = true
      window.speechSynthesis.removeEventListener?.('voiceschanged', onChanged)
      resolve(getLoadedVoices())
    }
    const onChanged = () => {
      if (getLoadedVoices().length > 0) finish()
    }
    window.speechSynthesis.addEventListener?.('voiceschanged', onChanged)
    setTimeout(finish, timeoutMs)
  })
}

function isEnglishVoice(voice) {
  return /^en([-_]|$)/i.test(voice?.lang || '')
}

/**
 * Strictly selects the best compatible voice for the requested language.
 * NEVER returns an English voice when Telugu (te-IN) or Hindi (hi-IN) is requested.
 */
export function selectBestVoice(voices, requestedLang, preferredVoiceURI = '') {
  const lang = normalizeLangCode(requestedLang)
  const list = Array.isArray(voices) ? voices : []
  if (list.length === 0) {
    return { voice: null, matchType: 'NO_VOICES_LOADED', compatible: false, requestedLang: lang }
  }

  // Respect explicit user voice selection only if it is actually compatible with requested language
  if (preferredVoiceURI) {
    const manual = list.find((v) => v.voiceURI === preferredVoiceURI)
    if (manual && isVoiceCompatible(manual, lang)) {
      return { voice: manual, matchType: 'MANUAL_SELECTED', compatible: true, requestedLang: lang }
    }
  }

  const targetExact = lang.toLowerCase()
  const basePrefix = targetExact.split('-')[0]

  // 1. Exact locale match (e.g., te-IN, hi-IN, en-IN)
  const exactMatches = list.filter((v) => (v.lang || '').replace('_', '-').toLowerCase() === targetExact)
  if (exactMatches.length > 0) {
    // Prefer local or natural/neural Indian voices if multiple exist
    const preferred = exactMatches.find((v) => /natural|neural|shruti|mohan|swara|madhur|neerja|prabhat|google/i.test(v.name)) || exactMatches[0]
    return { voice: preferred, matchType: 'EXACT_LOCALE', compatible: true, requestedLang: lang }
  }

  // 2. Same base language match (e.g., te, te-XX, hi, en-GB/en-US for English)
  const baseMatches = list.filter((v) => {
    const vl = (v.lang || '').replace('_', '-').toLowerCase()
    if (vl.startsWith(`${basePrefix}-`) || vl === basePrefix) return true
    if (lang === 'te-IN' && /telugu/i.test(v.name || '') && !isEnglishVoice(v)) return true
    if (lang === 'hi-IN' && /hindi/i.test(v.name || '') && !isEnglishVoice(v)) return true
    return false
  })

  if (baseMatches.length > 0) {
    return { voice: baseMatches[0], matchType: 'LANGUAGE_FAMILY', compatible: true, requestedLang: lang }
  }

  // 3. No compatible voice exists — explicitly refuse to fall back to English for Telugu/Hindi
  return { voice: null, matchType: 'NO_COMPATIBLE_VOICE', compatible: false, requestedLang: lang }
}

export function isVoiceCompatible(voice, requestedLang) {
  if (!voice) return false
  const lang = normalizeLangCode(requestedLang)
  const vl = (voice.lang || '').replace('_', '-').toLowerCase()
  const base = lang.toLowerCase().split('-')[0]
  if (vl === lang.toLowerCase() || vl === base || vl.startsWith(`${base}-`)) return true
  if (lang === 'te-IN' && /telugu/i.test(voice.name || '') && !isEnglishVoice(voice)) return true
  if (lang === 'hi-IN' && /hindi/i.test(voice.name || '') && !isEnglishVoice(voice)) return true
  return false
}

export function getCompatibleVoices(voices, requestedLang) {
  const lang = normalizeLangCode(requestedLang)
  return (Array.isArray(voices) ? voices : []).filter((v) => isVoiceCompatible(v, lang))
}

export function getLanguageAvailability(voices) {
  const te = selectBestVoice(voices, 'te-IN')
  const en = selectBestVoice(voices, 'en-IN')
  const hi = selectBestVoice(voices, 'hi-IN')
  return {
    'te-IN': { available: te.compatible, voice: te.voice, matchType: te.matchType },
    'en-IN': { available: en.compatible, voice: en.voice, matchType: en.matchType },
    'hi-IN': { available: hi.compatible, voice: hi.voice, matchType: hi.matchType },
  }
}

/**
 * Splits text into natural, Unicode-safe chunks so long Telugu/Hindi/English
 * utterances do not get truncated by browser speechSynthesis limits.
 */
export function chunkTextForSpeech(text, maxChunkLength = 160) {
  const cleaned = String(text || '').replace(/\s+/g, ' ').trim()
  if (!cleaned) return []
  if (cleaned.length <= maxChunkLength) return [cleaned]

  // Split on sentence boundaries including Devanagari danda (।) while keeping punctuation intact
  const sentences = cleaned.split(/(?<=[.!?।;])\s+/)
  const chunks = []
  let current = ''

  for (const sentence of sentences) {
    if (!sentence) continue
    if (sentence.length > maxChunkLength) {
      if (current) {
        chunks.push(current.trim())
        current = ''
      }
      // Split overly long sentence on commas/spaces without altering characters
      const subParts = sentence.split(/(?<=,)\s+/)
      let sub = ''
      for (const part of subParts) {
        if ((sub + ' ' + part).trim().length <= maxChunkLength) {
          sub = (sub ? `${sub} ${part}` : part).trim()
        } else {
          if (sub) chunks.push(sub)
          if (part.length <= maxChunkLength) {
            sub = part
          } else {
            // Word-level safe split
            const words = part.split(' ')
            let wBuf = ''
            for (const w of words) {
              if ((wBuf + ' ' + w).trim().length <= maxChunkLength) {
                wBuf = (wBuf ? `${wBuf} ${w}` : w).trim()
              } else {
                if (wBuf) chunks.push(wBuf)
                wBuf = w
              }
            }
            sub = wBuf
          }
        }
      }
      if (sub) chunks.push(sub)
    } else if ((current + ' ' + sentence).trim().length <= maxChunkLength) {
      current = (current ? `${current} ${sentence}` : sentence).trim()
    } else {
      if (current) chunks.push(current.trim())
      current = sentence
    }
  }
  if (current) chunks.push(current.trim())
  return chunks
}

/**
 * Stops any active browser utterance AND any active server-synthesized HTMLAudioElement.
 */
export function stopAllSpeech() {
  activeRunId += 1
  if (cancelTimer) {
    clearTimeout(cancelTimer)
    cancelTimer = null
  }
  if (activeAudio) {
    try {
      activeAudio.onplay = null
      activeAudio.onended = null
      activeAudio.onerror = null
      activeAudio.pause()
      activeAudio.currentTime = 0
    } catch {}
    activeAudio = null
  }
  if (activeObjectUrl) {
    try { URL.revokeObjectURL(activeObjectUrl) } catch {}
    activeObjectUrl = null
  }
  if (isSpeechSynthesisSupported()) {
    try {
      window.speechSynthesis.cancel()
    } catch {}
  }
}

/**
 * Converts base64 MP3/WAV returned by backend Azure/OpenAI TTS to a Blob URL
 * for reliable long-response playback and instant Replay/Stop in Chrome/Edge.
 */
export function playAudioBase64(base64, mimeType = 'audio/mpeg', { volume = 1.0, onStart, onEnd, onError } = {}) {
  stopAllSpeech()
  if (!base64 || typeof base64 !== 'string') {
    onError?.('Server returned empty audio payload.')
    return { started: false }
  }
  const runId = activeRunId
  let audioUrl = null
  try {
    const binary = atob(base64)
    const bytes = new Uint8Array(binary.length)
    for (let i = 0; i < binary.length; i += 1) {
      bytes[i] = binary.charCodeAt(i)
    }
    const blob = new Blob([bytes], { type: mimeType })
    audioUrl = URL.createObjectURL(blob)
    activeObjectUrl = audioUrl
  } catch (err) {
    onError?.(`Failed to decode audio bytes: ${err?.message || 'invalid base64'}`)
    return { started: false }
  }

  const audio = new Audio(audioUrl)
  audio.volume = Math.max(0, Math.min(1, volume))
  activeAudio = audio

  const cleanup = () => {
    if (runId === activeRunId) {
      activeAudio = null
      if (activeObjectUrl) {
        try { URL.revokeObjectURL(activeObjectUrl) } catch {}
        activeObjectUrl = null
      }
    }
  }

  audio.onplay = () => { if (runId === activeRunId) onStart?.() }
  audio.onended = () => {
    if (runId === activeRunId) {
      cleanup()
      onEnd?.()
    }
  }
  audio.onerror = () => {
    if (runId === activeRunId) {
      cleanup()
      onError?.(`Server audio playback failed (${mimeType}).`)
    }
  }
  audio.play().catch((err) => {
    if (runId === activeRunId) {
      cleanup()
      onError?.(`Audio playback blocked or failed: ${err?.message || 'unknown error'}`)
    }
  })
  return { started: true, mimeType }
}

/**
 * Speaks text sequentially using a verified compatible browser voice.
 * Refuses to speak Telugu/Hindi using an English voice.
 */
export async function speakWithBrowserTts(text, options = {}) {
  const {
    language = 'en-IN',
    voiceURI = '',
    rate,
    pitch,
    volume,
    onStart,
    onEnd,
    onBlocked,
    onError,
  } = options

  stopAllSpeech()
  const runId = activeRunId
  const lang = normalizeLangCode(language)
  const defaults = LANGUAGE_DEFAULTS[lang] || LANGUAGE_DEFAULTS['en-IN']

  if (!isSpeechSynthesisSupported()) {
    onBlocked?.({ reason: 'UNSUPPORTED_BROWSER', message: 'Browser speechSynthesis is not supported.' })
    return { started: false, reason: 'UNSUPPORTED_BROWSER', voice: null }
  }

  const voices = await waitForVoices(1500)
  if (runId !== activeRunId) return { started: false, reason: 'CANCELLED', voice: null }

  const selection = selectBestVoice(voices, lang, voiceURI)
  if (!selection.compatible || !selection.voice) {
    const msg = lang === 'te-IN'
      ? 'No compatible Telugu (te-IN) voice is installed in this browser/OS. Refusing to read Telugu text with an English voice. Text response remains visible; set SARVAM_API_KEY in backend env for Sarvam AI bulbul:v4-flash Telugu audio, or install the Windows Telugu Language Pack.'
      : lang === 'hi-IN'
      ? 'No compatible Hindi (hi-IN) voice is installed in this browser/OS. Refusing to read Hindi text with an English voice.'
      : 'No compatible English voice is installed in this browser/OS.'
    onBlocked?.({ reason: 'NO_COMPATIBLE_VOICE', requestedLang: lang, message: msg })
    return { started: false, reason: 'NO_COMPATIBLE_VOICE', voice: null }
  }

  const chunks = chunkTextForSpeech(text)
  if (chunks.length === 0) return { started: false, reason: 'EMPTY_TEXT', voice: selection.voice }

  const finalRate = typeof rate === 'number' ? rate : defaults.rate
  const finalPitch = typeof pitch === 'number' ? pitch : defaults.pitch
  const finalVolume = typeof volume === 'number' ? volume : defaults.volume

  // Small delay after cancel() avoids Chrome/Edge silently dropping the next utterance
  await new Promise((resolve) => {
    cancelTimer = setTimeout(() => { cancelTimer = null; resolve() }, 60)
  })
  if (runId !== activeRunId) return { started: false, reason: 'CANCELLED', voice: selection.voice }

  const speakChunk = (index) => {
    if (runId !== activeRunId) return
    if (index >= chunks.length) {
      onEnd?.()
      return
    }
    const utter = new SpeechSynthesisUtterance(chunks[index])
    // Preserve exact Unicode string verbatim (no transliteration)
    utter.voice = selection.voice
    utter.lang = selection.voice.lang || lang
    utter.rate = Math.max(0.5, Math.min(2.0, finalRate))
    utter.pitch = Math.max(0.5, Math.min(2.0, finalPitch))
    utter.volume = Math.max(0.0, Math.min(1.0, finalVolume))

    if (index === 0) {
      utter.onstart = () => { if (runId === activeRunId) onStart?.(selection.voice) }
    }
    utter.onend = () => {
      if (runId !== activeRunId) return
      speakChunk(index + 1)
    }
    utter.onerror = (event) => {
      if (runId !== activeRunId) return
      // 'canceled' and 'interrupted' are expected when user stops or switches language
      if (event.error === 'canceled' || event.error === 'interrupted') return
      onError?.(`Speech synthesis error (${event.error}) using voice "${selection.voice.name}"`)
    }
    window.speechSynthesis.speak(utter)
  }

  speakChunk(0)
  return { started: true, voice: selection.voice, matchType: selection.matchType, chunks: chunks.length }
}

