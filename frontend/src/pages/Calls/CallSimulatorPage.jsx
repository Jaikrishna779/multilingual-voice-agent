import React, { useCallback, useEffect, useRef, useState } from 'react'
import {
  Mic, MicOff, PhoneCall, PhoneOutgoing, PhoneOff, Send,
  ShieldCheck, UserCheck, Volume2, Radio
} from 'lucide-react'
import api from '../../services/api'
import {
  LANGUAGE_DEFAULTS,
  getLanguageAvailability,
  getLoadedVoices,
  isSpeechSynthesisSupported,
  normalizeLangCode,
  playAudioBase64,
  selectBestVoice,
  speakWithBrowserTts,
  stopAllSpeech,
  waitForVoices,
} from '../../utils/speechSynthesisManager'
import {
  VOICE_STATES,
  VOICE_STATE_META,
  canResumeListening,
  shouldAcceptTranscript,
  transitionVoiceState,
} from '../../utils/voiceCallStateMachine'
import {
  AutoVoiceListener,
  isSpeechRecognitionSupported,
} from '../../utils/autoVoiceListener'

const SAMPLE_PROMPTS = {
  BANKING: [
    { label: 'Balance (Auth Gate)', text: 'I want to check my balance' },
    { label: 'Complete Auth', text: 'Authentication completed' },
    { label: 'Home Loan Rate', text: 'What is the home loan interest rate?' },
    { label: 'What is UPI?', text: 'What is UPI?' },
    { label: 'Telugu Lost Card', text: 'నా ATM కార్డు పోయింది. ఏం చేయాలి?' },
    { label: 'Hindi Balance', text: 'मेरा बैंक बैलेंस कितना है?' },
    { label: 'Fraud Alert (1930)', text: 'Unauthorized fraud transaction happened on my account!' },
    { label: 'Test OTP Block', text: 'My OTP is 456789' },
  ],
}

const SILENCE_PROMPT_MS = 18000

export default function CallSimulatorPage() {
  const [config, setConfig] = useState({
    businessType: 'BANKING',
    language: 'en-IN',
    customerPhone: '+919848000101',
    customerName: 'Ramesh Kumar',
    purpose: 'Account & banking enquiry',
    manualLanguageOverride: false,
  })
  const [voiceSettings] = useState({
    'te-IN': { rate: LANGUAGE_DEFAULTS['te-IN'].rate, pitch: 1.0, volume: 1.0, voiceURI: '' },
    'en-IN': { rate: LANGUAGE_DEFAULTS['en-IN'].rate, pitch: 1.0, volume: 1.0, voiceURI: '' },
    'hi-IN': { rate: LANGUAGE_DEFAULTS['hi-IN'].rate, pitch: 1.0, volume: 1.0, voiceURI: '' },
  })
  const [activeCall, setActiveCall] = useState(null)
  const [messages, setMessages] = useState([])
  const [input, setInput] = useState('')
  const [autoSpeak, setAutoSpeak] = useState(true)
  const [autoListen, setAutoListen] = useState(true)
  const [voiceState, setVoiceState] = useState(VOICE_STATES.IDLE)
  const [isMicActive, setIsMicActive] = useState(false)
  const [micPermission, setMicPermission] = useState(
    isSpeechRecognitionSupported() ? 'PROMPT' : 'UNAVAILABLE'
  )
  const [interimTranscript, setInterimTranscript] = useState('')
  const [audioFormat] = useState('mp3')
  const [ttsStatus, setTtsStatus] = useState(null)
  const [statusNote, setStatusNote] = useState('')
  const [voiceWarning, setVoiceWarning] = useState('')
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)
  const [voiceList, setVoiceList] = useState([])
  const [lastDiagnostics, setLastDiagnostics] = useState(null)
  const [showDiagnostics, setShowDiagnostics] = useState(false)

  // Mutable refs avoid stale closures inside async TTS/STT callbacks
  const listenerRef = useRef(null)
  const chatEndRef = useRef(null)
  const voiceStateRef = useRef(VOICE_STATES.IDLE)
  const activeCallRef = useRef(null)
  const configRef = useRef(config)
  const autoListenRef = useRef(autoListen)
  const autoSpeakRef = useRef(autoSpeak)
  const micPermissionRef = useRef(micPermission)
  const ttsStatusRef = useRef(ttsStatus)
  const voiceListRef = useRef(voiceList)
  const lastSubmittedRef = useRef({ text: '', at: 0 })
  const lastAiReplyRef = useRef('')
  const silencePromptTimerRef = useRef(null)
  const silencePromptCountRef = useRef(0)
  const mountedRef = useRef(true)

  useEffect(() => { activeCallRef.current = activeCall }, [activeCall])
  useEffect(() => { configRef.current = config }, [config])
  useEffect(() => { autoListenRef.current = autoListen }, [autoListen])
  useEffect(() => { autoSpeakRef.current = autoSpeak }, [autoSpeak])
  useEffect(() => { micPermissionRef.current = micPermission }, [micPermission])
  useEffect(() => { ttsStatusRef.current = ttsStatus }, [ttsStatus])
  useEffect(() => { voiceListRef.current = voiceList }, [voiceList])

  const setSafeVoiceState = useCallback((nextState) => {
    const resolved = transitionVoiceState(voiceStateRef.current, nextState)
    voiceStateRef.current = resolved
    if (mountedRef.current) setVoiceState(resolved)
    return resolved
  }, [])

  const clearSilencePromptTimer = useCallback(() => {
    if (silencePromptTimerRef.current) {
      clearTimeout(silencePromptTimerRef.current)
      silencePromptTimerRef.current = null
    }
  }, [])

  const pauseListening = useCallback(() => {
    clearSilencePromptTimer()
    listenerRef.current?.pause()
    if (mountedRef.current) {
      setIsMicActive(false)
      setInterimTranscript('')
    }
  }, [clearSilencePromptTimer])

  const stopListeningFully = useCallback(() => {
    clearSilencePromptTimer()
    listenerRef.current?.stop({ releaseStream: true })
    if (mountedRef.current) {
      setIsMicActive(false)
      setInterimTranscript('')
    }
  }, [clearSilencePromptTimer])

  const sendMessageRef = useRef(null)
  const speakTextRef = useRef(null)

  const scheduleGentleSilencePrompt = useCallback(() => {
    clearSilencePromptTimer()
    const call = activeCallRef.current
    if (!call || call.status !== 'IN_PROGRESS') return
    if (silencePromptCountRef.current >= 2) return // Keep listening quietly without nagging forever

    silencePromptTimerRef.current = setTimeout(() => {
      silencePromptTimerRef.current = null
      const liveCall = activeCallRef.current
      if (!liveCall || liveCall.status !== 'IN_PROGRESS') return
      if (voiceStateRef.current !== VOICE_STATES.LISTENING && voiceStateRef.current !== VOICE_STATES.WAITING_FOR_CUSTOMER) return

      silencePromptCountRef.current += 1
      const lang = normalizeLangCode(configRef.current.language)
      const gentleText = lang === 'te-IN'
        ? 'నేను లైన్‌లోనే ఉన్నాను. మీకు ఇంకా ఏమైనా సహాయం కావాలా?'
        : lang === 'hi-IN'
          ? 'मैं लाइन पर ही हूँ। क्या मैं आपकी कोई और मदद कर सकता हूँ?'
          : 'I am still here on the line whenever you are ready to speak.'

      setSafeVoiceState(VOICE_STATES.WAITING_FOR_CUSTOMER)
      setMessages((prev) => [...prev, {
        id: `prompt-${Date.now()}`,
        role: 'ASSISTANT',
        language: lang,
        content: gentleText,
        detectedIntent: 'WAITING_FOR_CUSTOMER',
        providerMode: 'LOCAL_SILENCE_PROMPT',
      }])
      speakTextRef.current?.(gentleText, lang)
    }, SILENCE_PROMPT_MS)
  }, [clearSilencePromptTimer, setSafeVoiceState])

  const resumeListeningIfAllowed = useCallback((langOverride) => {
    const call = activeCallRef.current
    const lang = normalizeLangCode(langOverride || configRef.current.language)
    if (!call || call.status !== 'IN_PROGRESS') return

    // Never auto-listen when disabled or mic unavailable; wait politely for text/manual action
    if (!autoListenRef.current || !isSpeechRecognitionSupported()
      || micPermissionRef.current === 'DENIED' || micPermissionRef.current === 'UNAVAILABLE') {
      setSafeVoiceState(VOICE_STATES.WAITING_FOR_CUSTOMER)
      return
    }

    const next = setSafeVoiceState(VOICE_STATES.LISTENING)
    if (canResumeListening(next, call.status, autoListenRef.current, micPermissionRef.current)) {
      listenerRef.current?.resume(lang)
      scheduleGentleSilencePrompt()
    }
  }, [scheduleGentleSilencePrompt, setSafeVoiceState])

  const speakText = useCallback(async (text, requestedLang, { force = false } = {}) => {
    if (!text) return
    if (!autoSpeakRef.current && !force) {
      resumeListeningIfAllowed(requestedLang)
      return
    }

    const lang = normalizeLangCode(requestedLang || configRef.current.language)
    const prefs = voiceSettings[lang] || LANGUAGE_DEFAULTS[lang]
    const availability = getLanguageAvailability(voiceListRef.current)
    const currentTtsStatus = ttsStatusRef.current

    // CRITICAL: Pause microphone BEFORE AI speech begins so AI audio cannot trigger echo/feedback
    pauseListening()
    stopAllSpeech()
    setVoiceWarning('')
    lastAiReplyRef.current = text
    setSafeVoiceState(VOICE_STATES.AI_SPEAKING)

    const onSpeechDone = () => {
      if (!mountedRef.current) return
      const call = activeCallRef.current
      if (call && call.status === 'IN_PROGRESS') {
        resumeListeningIfAllowed(lang)
      } else if (call?.status === 'TRANSFERRED') {
        setSafeVoiceState(VOICE_STATES.TRANSFERRED)
      } else if (call?.status === 'COMPLETED') {
        setSafeVoiceState(VOICE_STATES.COMPLETED)
      } else {
        setSafeVoiceState(VOICE_STATES.IDLE)
      }
    }

    // 1. Backend Sarvam AI TTS (bulbul:v4-flash) when configured, or always for Telugu when no local voice exists
    const shouldCallBackendTts =
      Boolean(currentTtsStatus?.sarvamConfigured) ||
      Boolean(currentTtsStatus?.openAiTtsConfigured) ||
      !availability[lang]?.available ||
      lang === 'te-IN'

    if (shouldCallBackendTts) {
      try {
        const { data } = await api.post(`/ai/voice/synthesize?format=${audioFormat}&pace=${prefs.rate}`, {
          text,
          language: lang,
        })
        if (!data.browserTtsFallback && data.audioBase64) {
          setStatusNote(data.message)
          playAudioBase64(data.audioBase64, data.mimeType || (audioFormat === 'wav' ? 'audio/wav' : 'audio/mpeg'), {
            volume: prefs.volume,
            onStart: () => setSafeVoiceState(VOICE_STATES.AI_SPEAKING),
            onEnd: onSpeechDone,
            onError: (msg) => { setVoiceWarning(msg); onSpeechDone() },
          })
          return
        }
        if (data.providerMode === 'SARVAM_TTS_ERROR' || data.providerMode === 'TTS_ERROR') {
          setVoiceWarning(`${data.providerMode}: ${data.message}`)
          if (!availability[lang]?.available) {
            onSpeechDone()
            return
          }
        } else if (data.message) {
          setStatusNote(data.message)
        }
      } catch (err) {
        const msg = err.response?.data?.message || 'Backend TTS request failed.'
        setVoiceWarning(msg)
        if (!availability[lang]?.available) {
          onSpeechDone()
          return
        }
      }
    }

    // 2. Strict browser speechSynthesis (NEVER falls back to English for Telugu/Hindi)
    const result = await speakWithBrowserTts(text, {
      language: lang,
      voiceURI: prefs.voiceURI,
      rate: prefs.rate,
      pitch: prefs.pitch,
      volume: prefs.volume,
      onStart: () => setSafeVoiceState(VOICE_STATES.AI_SPEAKING),
      onEnd: onSpeechDone,
      onBlocked: ({ message }) => {
        setVoiceWarning(message)
        onSpeechDone()
      },
      onError: (msg) => {
        setError(msg)
        onSpeechDone()
      },
    })
    if (!result.started) {
      onSpeechDone()
    }
  }, [audioFormat, pauseListening, resumeListeningIfAllowed, setSafeVoiceState, voiceSettings])

  useEffect(() => { speakTextRef.current = speakText }, [speakText])

  // Initialize single AutoVoiceListener + voice list + backend TTS status once
  useEffect(() => {
    mountedRef.current = true

    listenerRef.current = new AutoVoiceListener({
      endOfSpeechMs: 1500,
      restartDelayMs: 320,
      onPermissionChange: (perm) => {
        micPermissionRef.current = perm
        if (mountedRef.current) setMicPermission(perm)
      },
      onListeningChange: (listening) => {
        if (mountedRef.current) setIsMicActive(listening)
      },
      onSpeechStart: () => {
        clearSilencePromptTimer()
        silencePromptCountRef.current = 0
        if (voiceStateRef.current === VOICE_STATES.LISTENING || voiceStateRef.current === VOICE_STATES.WAITING_FOR_CUSTOMER) {
          setSafeVoiceState(VOICE_STATES.CUSTOMER_SPEAKING)
        }
      },
      onInterim: (text) => {
        if (mountedRef.current) setInterimTranscript(text)
      },
      onFinalUtterance: (utterance) => {
        if (!mountedRef.current) return
        const check = shouldAcceptTranscript(utterance, {
          lastSubmittedText: lastSubmittedRef.current.text,
          lastSubmittedAt: lastSubmittedRef.current.at,
          lastAiReply: lastAiReplyRef.current,
          voiceState: voiceStateRef.current,
        })
        if (!check.accept) {
          if (activeCallRef.current?.status === 'IN_PROGRESS'
            && voiceStateRef.current !== VOICE_STATES.AI_SPEAKING
            && voiceStateRef.current !== VOICE_STATES.PROCESSING) {
            setSafeVoiceState(VOICE_STATES.LISTENING)
          }
          return
        }
        sendMessageRef.current?.(check.text, { fromVoice: true })
      },
      onError: (msg) => {
        if (mountedRef.current) setVoiceWarning(msg)
      },
    })

    const refreshVoices = () => {
      if (!mountedRef.current) return
      setVoiceList(getLoadedVoices())
    }
    if (isSpeechSynthesisSupported()) {
      waitForVoices(2000).then((v) => { if (mountedRef.current) setVoiceList(v) })
      window.speechSynthesis.addEventListener?.('voiceschanged', refreshVoices)
    }
    api.get('/ai/voice/status').then((r) => { if (mountedRef.current) setTtsStatus(r.data) }).catch(() => {})

    return () => {
      mountedRef.current = false
      clearSilencePromptTimer()
      window.speechSynthesis?.removeEventListener?.('voiceschanged', refreshVoices)
      listenerRef.current?.stop({ releaseStream: true })
      stopAllSpeech()
    }
  }, [clearSilencePromptTimer, setSafeVoiceState])

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, interimTranscript])

  const currentLang = normalizeLangCode(config.language)

  const handleLanguageChange = (newLang) => {
    stopAllSpeech()
    setVoiceWarning('')
    setConfig((prev) => ({ ...prev, language: newLang }))
    listenerRef.current?.setLanguage(newLang)
    if (ttsStatus?.sarvamConfigured) {
      const speaker = ttsStatus.configuredSpeakers?.[newLang] || ttsStatus.sarvamModel
      setStatusNote(`Language switched to ${newLang}. Sarvam AI Neural TTS (${speaker}) is ready.`)
    } else {
      const match = selectBestVoice(getLoadedVoices(), newLang, voiceSettings[newLang]?.voiceURI)
      if (match.compatible && match.voice) {
        setStatusNote(`Language switched to ${newLang}. Selected browser voice: ${match.voice.name} (${match.voice.lang})`)
      } else {
        setVoiceWarning(`No compatible ${newLang} voice is installed in this browser/OS. Text replies remain visible, and English voice fallback is blocked.`)
      }
    }
    if (activeCallRef.current?.status === 'IN_PROGRESS' && voiceStateRef.current === VOICE_STATES.AI_SPEAKING) {
      resumeListeningIfAllowed(newLang)
    }
  }

  const startCall = async (direction) => {
    stopListeningFully()
    stopAllSpeech()
    silencePromptCountRef.current = 0
    lastSubmittedRef.current = { text: '', at: 0 }
    lastAiReplyRef.current = ''
    setError(''); setStatusNote(''); setVoiceWarning(''); setLastDiagnostics(null)

    try {
      const endpoint = direction === 'INCOMING' ? '/calls/incoming' : '/calls/outgoing'
      const payload = direction === 'INCOMING'
        ? {
            customerPhone: config.customerPhone,
            businessType: config.businessType,
            language: config.language,
            provider: 'SIMULATOR',
            customerName: config.customerName,
          }
        : {
            customerPhone: config.customerPhone,
            businessType: config.businessType,
            language: config.language,
            purpose: config.purpose,
            provider: 'SIMULATOR',
            consentVerified: true,
            simulatorMode: true,
            customerName: config.customerName,
          }
      const { data } = await api.post(endpoint, payload)
      activeCallRef.current = data.call
      setActiveCall(data.call)
      setMessages(data.messages || [])

      // Request microphone permission ONCE per call when Auto-Listening is enabled
      if (autoListenRef.current) {
        if (!isSpeechRecognitionSupported()) {
          setMicPermission('UNAVAILABLE')
          setVoiceWarning('Automatic listening is unavailable in this browser (no Web Speech API). Use Chrome/Edge or continue with text input below.')
        } else {
          const perm = await listenerRef.current?.ensurePermission()
          micPermissionRef.current = perm
          setMicPermission(perm)
        }
      }

      setStatusNote(`Simulated ${direction} call started. Hands-free listening starts automatically after the greeting.`)
      const greeting = data.messages?.[0]?.content
      if (greeting) {
        await speakText(greeting, data.call.language)
      } else {
        resumeListeningIfAllowed(data.call.language)
      }
    } catch (e) {
      setError(e.response?.data?.message || 'Failed to start simulated call')
    }
  }

  const sendMessage = useCallback(async (textOverride, { fromVoice = false } = {}) => {
    const call = activeCallRef.current
    const text = (textOverride !== undefined ? textOverride : input).trim()
    if (!call || call.status !== 'IN_PROGRESS' || !text) return

    // Deduplicate rapid accidental double-clicks or double STT flushes
    const now = Date.now()
    if (fromVoice) {
      lastSubmittedRef.current = { text, at: now }
    } else if (text === lastSubmittedRef.current.text && (now - lastSubmittedRef.current.at) < 1200) {
      return
    } else {
      lastSubmittedRef.current = { text, at: now }
    }

    silencePromptCountRef.current = 0
    pauseListening()
    stopAllSpeech()
    setSafeVoiceState(VOICE_STATES.PROCESSING)
    setError(''); setSending(true)
    if (textOverride === undefined) setInput('')

    const tempCustomerMsg = { id: `tmp-${now}`, role: 'CUSTOMER', language: configRef.current.language, content: text }
    setMessages((prev) => [...prev, tempCustomerMsg])

    try {
      const { data } = await api.post('/ai/chat', {
        callId: call.id,
        message: text,
        businessType: call.businessType,
        preferredLanguage: configRef.current.language,
        manualLanguageOverride: configRef.current.manualLanguageOverride,
        customerPhone: call.customerPhone,
      })
      setMessages((prev) => [...prev, {
        id: `ai-${Date.now()}`,
        role: 'ASSISTANT',
        language: data.responseLanguage,
        content: data.reply,
        detectedIntent: data.intent,
        providerMode: data.providerMode,
      }])
      setLastDiagnostics(data.diagnostics || null)
      if (data.languageSwitched) {
        setConfig((prev) => ({ ...prev, language: data.responseLanguage }))
        listenerRef.current?.setLanguage(data.responseLanguage)
        setStatusNote(`Language switched to ${data.responseLanguage}. Updating voice and listener language.`)
      }
      if (data.requiresHumanTransfer) {
        const nextCall = { ...call, status: 'TRANSFERRED' }
        activeCallRef.current = nextCall
        setActiveCall(nextCall)
        stopListeningFully()
      } else if (data.shouldEndCall) {
        const nextCall = { ...call, status: 'COMPLETED' }
        activeCallRef.current = nextCall
        setActiveCall(nextCall)
        stopListeningFully()
      }
      await speakText(data.reply, data.responseLanguage)
    } catch (e) {
      setError(e.response?.data?.message || 'Failed to send message to AI engine')
      resumeListeningIfAllowed()
    } finally {
      setSending(false)
    }
  }, [input, pauseListening, resumeListeningIfAllowed, setSafeVoiceState, speakText, stopListeningFully])

  useEffect(() => { sendMessageRef.current = sendMessage }, [sendMessage])

  const handleToggleAutoListen = async () => {
    const next = !autoListen
    setAutoListen(next)
    autoListenRef.current = next
    if (!next) {
      pauseListening()
      if (activeCallRef.current?.status === 'IN_PROGRESS' && voiceStateRef.current === VOICE_STATES.LISTENING) {
        setSafeVoiceState(VOICE_STATES.WAITING_FOR_CUSTOMER)
      }
      return
    }
    if (activeCallRef.current?.status === 'IN_PROGRESS'
      && voiceStateRef.current !== VOICE_STATES.AI_SPEAKING
      && voiceStateRef.current !== VOICE_STATES.PROCESSING) {
      const started = await listenerRef.current?.start(configRef.current.language)
      if (started) {
        setSafeVoiceState(VOICE_STATES.LISTENING)
        scheduleGentleSilencePrompt()
      }
    }
  }

  const startManualListening = async () => {
    if (!activeCallRef.current || activeCallRef.current.status !== 'IN_PROGRESS') return
    if (!isSpeechRecognitionSupported()) {
      setError('Browser Web Speech API is not supported here. Use Chrome/Edge or type messages below.')
      return
    }
    stopAllSpeech()
    setError('')
    const started = await listenerRef.current?.start(configRef.current.language)
    if (started) {
      setSafeVoiceState(VOICE_STATES.LISTENING)
      scheduleGentleSilencePrompt()
    }
  }

  const stopManualListening = () => {
    pauseListening()
    if (activeCallRef.current?.status === 'IN_PROGRESS') {
      setSafeVoiceState(VOICE_STATES.WAITING_FOR_CUSTOMER)
    }
  }

  const verifyBankingAuth = async () => {
    if (!activeCall) return
    await api.post(`/calls/${activeCall.id}/verify-auth`)
    setActiveCall((prev) => ({ ...prev, authVerified: true }))
    setStatusNote('Simulated secure customer authentication marked VERIFIED.')
  }

  const transferHuman = async () => {
    if (!activeCall) return
    stopListeningFully()
    stopAllSpeech()
    await api.post(`/calls/${activeCall.id}/transfer`, {})
    const nextCall = { ...activeCall, status: 'TRANSFERRED' }
    activeCallRef.current = nextCall
    setActiveCall(nextCall)
    setSafeVoiceState(VOICE_STATES.TRANSFERRED)
    setStatusNote('Transfer request logged and call handed off. (No live human agent is connected in simulator mode.)')
  }

  const endCall = async () => {
    if (!activeCall) return
    stopListeningFully()
    stopAllSpeech()
    await api.post(`/calls/${activeCall.id}/end`, { reason: 'Manually ended in Local Call Simulator' })
    const nextCall = { ...activeCall, status: 'COMPLETED' }
    activeCallRef.current = nextCall
    setActiveCall(nextCall)
    setSafeVoiceState(VOICE_STATES.COMPLETED)
    setStatusNote('Call manually ended. Full transcript saved to Call History.')
  }

  const stateMeta = VOICE_STATE_META[voiceState] || VOICE_STATE_META.IDLE

  return (
    <div>
      {error && <div className="alert alert-danger">{error}</div>}
      {voiceWarning && <div className="alert alert-danger"><strong>Voice Notice:</strong> {voiceWarning}</div>}
      {statusNote && <div className="alert alert-info">{statusNote}</div>}

      <div className="grid grid-3" style={{ alignItems: 'start', marginBottom: 18 }}>
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">ABC Bank Controls</h3>
            <span className="badge badge-blue">BANKING-ONLY</span>
          </div>

          <div className="form-group">
            <label>Active Business Domain</label>
            <input className="input" value="ABC Bank (Banking-Only · Phase 1)" readOnly />
          </div>

          <div className="form-group">
            <label>Language (Auto-switch supported mid-call)</label>
            <select className="select" value={currentLang} onChange={(e) => handleLanguageChange(e.target.value)}>
              <option value="en-IN">English (en-IN)</option>
              <option value="te-IN">Telugu (te-IN - తెలుగు)</option>
              <option value="hi-IN">Hindi (hi-IN - हिंदी)</option>
            </select>
          </div>

          <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: '0.8rem', marginBottom: 8 }}>
            <input type="checkbox" checked={config.manualLanguageOverride}
              onChange={(e) => setConfig({ ...config, manualLanguageOverride: e.target.checked })} />
            Lock reply to selected language (disable auto-detect)
          </label>

          <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: '0.8rem', marginBottom: 8 }}>
            <input type="checkbox" checked={autoSpeak} onChange={(e) => setAutoSpeak(e.target.checked)} />
            <Volume2 size={14} /> Speak AI responses aloud
          </label>

          <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: '0.8rem', marginBottom: 12 }}>
            <input type="checkbox" checked={autoListen} onChange={handleToggleAutoListen} />
            <Radio size={14} /> Automatic Listening: <strong>{autoListen ? 'ON' : 'OFF'}</strong>
          </label>

          {lastDiagnostics?.collectedInfo && Object.keys(lastDiagnostics.collectedInfo).length > 0 && (
            <div style={{ marginBottom: 12, padding: 10, background: '#eff6ff', borderRadius: 8, border: '1px solid #bfdbfe', fontSize: '0.76rem' }}>
              <div style={{ fontWeight: 700, marginBottom: 4, color: '#1e40af' }}>Collected Information</div>
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                {Object.entries(lastDiagnostics.collectedInfo).map(([k, v]) => (
                  <span key={k} className="badge badge-blue">{k}: {String(v)}</span>
                ))}
              </div>
            </div>
          )}

          <div className="form-group">
            <label>Customer Phone</label>
            <input className="input" value={config.customerPhone} onChange={(e) => setConfig({ ...config, customerPhone: e.target.value })} />
          </div>
          <div className="form-group">
            <label>Customer Name</label>
            <input className="input" value={config.customerName} onChange={(e) => setConfig({ ...config, customerName: e.target.value })} />
          </div>
          <div className="form-group">
            <label>Outgoing Call Purpose</label>
            <input className="input" value={config.purpose} onChange={(e) => setConfig({ ...config, purpose: e.target.value })} />
          </div>

          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 10 }}>
            <button className="btn btn-success btn-sm" onClick={() => startCall('INCOMING')}>
              <PhoneCall size={14} /> Start Incoming
            </button>
            <button className="btn btn-primary btn-sm" onClick={() => startCall('OUTGOING')}>
              <PhoneOutgoing size={14} /> Start Outgoing
            </button>
          </div>

          {activeCall && activeCall.status === 'IN_PROGRESS' && (
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 12, paddingTop: 12, borderTop: '1px solid #e2e8f0' }}>
              <button className="btn btn-outline btn-sm" onClick={verifyBankingAuth} disabled={activeCall.authVerified}>
                <ShieldCheck size={14} /> {activeCall.authVerified ? 'Auth Verified' : 'Simulate Bank Auth'}
              </button>
              <button className="btn btn-outline btn-sm" onClick={startManualListening} disabled={isMicActive || voiceState === VOICE_STATES.AI_SPEAKING}>
                <Mic size={14} /> Start Listening
              </button>
              <button className="btn btn-outline btn-sm" onClick={stopManualListening} disabled={!isMicActive}>
                <MicOff size={14} /> Stop Listening
              </button>
              <button className="btn btn-warning btn-sm" onClick={transferHuman}>
                <UserCheck size={14} /> Transfer Human
              </button>
              <button className="btn btn-danger btn-sm" onClick={endCall}>
                <PhoneOff size={14} /> End Call
              </button>
            </div>
          )}
        </div>

        <div className="card" style={{ gridColumn: 'span 2' }}>
          <div className="card-header" style={{ flexWrap: 'wrap', gap: 8 }}>
            <h3 className="card-title">
              {activeCall ? `ABC Bank Live Call: ${activeCall.callSid}` : 'ABC Bank Customer Care'}
            </h3>
            <div style={{ display: 'flex', gap: 6, alignItems: 'center', flexWrap: 'wrap' }}>
              <span className={`badge ${stateMeta.badge}`}>{stateMeta.label}</span>
              <span className={`badge ${autoListen ? 'badge-green' : 'badge-gray'}`}>
                Auto-Listen: {autoListen ? 'ON' : 'OFF'}
              </span>
              <span className="badge badge-blue">{currentLang}</span>
              {activeCall && activeCall.status === 'IN_PROGRESS' && (
                <button className="btn btn-danger btn-sm" onClick={endCall}>
                  <PhoneOff size={13} /> End Call
                </button>
              )}
            </div>
          </div>

          <div className="chat-window">
            {messages.length === 0 && (
              <div style={{ margin: 'auto', textAlign: 'center', color: '#64748b' }}>
                Click <strong>Start Incoming</strong> or <strong>Start Outgoing</strong> to begin a hands-free simulated multilingual voice call.
              </div>
            )}
            {messages.map((m) => (
              <div key={m.id} className={`bubble ${m.role === 'CUSTOMER' ? 'bubble-customer' : 'bubble-assistant'}`}>
                <div>{m.content}</div>
                <div className="bubble-meta">
                  <span>{m.role}</span>
                  <span>{m.language}</span>
                  {m.detectedIntent && <span>intent: {m.detectedIntent}</span>}
                  {m.providerMode && (
                    <span className={`badge ${m.providerMode === 'SARVAM_LLM' ? 'badge-green' : m.providerMode === 'MOCK_LOCAL_AI' ? 'badge-amber' : 'badge-gray'}`} style={{ padding: '1px 6px', fontSize: '0.65rem' }}>
                      {m.providerMode}
                    </span>
                  )}
                  {m.role === 'ASSISTANT' && (
                    <button
                      type="button"
                      style={{ background: 'none', border: 'none', color: '#2563eb', cursor: 'pointer', fontSize: '0.7rem', fontWeight: 600 }}
                      onClick={() => speakText(m.content, m.language, { force: true })}
                    >
                      🔊 Replay
                    </button>
                  )}
                </div>
              </div>
            ))}
            {interimTranscript && (
              <div className="bubble bubble-customer" style={{ opacity: 0.7, fontStyle: 'italic' }}>
                <div>{interimTranscript}</div>
                <div className="bubble-meta"><span>Customer Speaking (live transcript)...</span></div>
              </div>
            )}
            <div ref={chatEndRef} />
          </div>

          {activeCall && activeCall.status === 'IN_PROGRESS' && (
            <>
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginTop: 10 }}>
                {SAMPLE_PROMPTS.BANKING.map((p) => (
                  <button key={p.label} className="btn btn-outline btn-sm" disabled={sending} onClick={() => sendMessage(p.text)}>
                    {p.label}
                  </button>
                ))}
                <button className="btn btn-outline btn-sm" disabled={sending} onClick={() => sendMessage('[silence]')}>
                  Test Silence
                </button>
              </div>

              <div style={{ display: 'flex', gap: 8, marginTop: 12 }}>
                <button
                  className={`btn ${isMicActive ? 'btn-success' : 'btn-outline'}`}
                  onClick={isMicActive ? stopManualListening : startManualListening}
                  disabled={voiceState === VOICE_STATES.AI_SPEAKING}
                  title="Manual microphone override (Auto-listening runs automatically during active calls)"
                >
                  {isMicActive ? <Mic size={16} /> : <MicOff size={16} />}
                  {isMicActive ? 'Listening' : 'Mic Off'}
                </button>
                <input
                  className="input"
                  placeholder="Speak hands-free, or type in English, తెలుగు, or हिंदी..."
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                  onKeyDown={(e) => e.key === 'Enter' && sendMessage()}
                />
                <button className="btn btn-primary" disabled={sending || !input.trim()} onClick={() => sendMessage()}>
                  <Send size={15} /> Send
                </button>
              </div>
            </>
          )}

          {lastDiagnostics && (
            <div style={{ marginTop: 14, padding: 12, background: '#f8fafc', borderRadius: 8, border: '1px solid #cbd5e1' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: showDiagnostics ? 8 : 0 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <span style={{ fontSize: '0.78rem', fontWeight: 700 }}>Dev AI Diagnostics</span>
                  <span className={`badge ${lastDiagnostics.verificationSource === 'DATABASE_VERIFIED' ? 'badge-green' : lastDiagnostics.verificationSource === 'KNOWLEDGE_BASE_VERIFIED' ? 'badge-purple' : lastDiagnostics.verificationSource === 'BUSINESS_RULE_VERIFIED' ? 'badge-blue' : lastDiagnostics.verificationSource === 'INFORMATION_UNAVAILABLE' ? 'badge-amber' : 'badge-gray'}`}>
                    {lastDiagnostics.verificationSource}
                  </span>
                  <span className="badge badge-gray">{lastDiagnostics.processingTimeMs} ms</span>
                  {lastDiagnostics.wordCount != null && <span className="badge badge-gray">{lastDiagnostics.wordCount} words</span>}
                </div>
                <button type="button" className="btn btn-outline btn-sm" onClick={() => setShowDiagnostics(!showDiagnostics)}>
                  {showDiagnostics ? 'Hide' : 'Show'} Diagnostics
                </button>
              </div>
              {showDiagnostics && (
                <div style={{ fontSize: '0.76rem', display: 'grid', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', gap: 6 }}>
                  <div><strong>Transcript:</strong> {lastDiagnostics.transcript}</div>
                  <div><strong>Language:</strong> {lastDiagnostics.detectedLanguage} → {lastDiagnostics.responseLanguage}</div>
                  <div><strong>Domain:</strong> {lastDiagnostics.businessDomain}</div>
                  <div><strong>Intent:</strong> <code>{lastDiagnostics.intent}</code></div>
                  <div><strong>LLM Model:</strong> <code>{lastDiagnostics.llmModel}</code></div>
                  <div><strong>DB Records:</strong> {lastDiagnostics.databaseRecordsSummary}</div>
                  {lastDiagnostics.knowledgeCount > 0 && (
                    <div style={{ gridColumn: 'span 2' }}><strong>KB Sources ({lastDiagnostics.knowledgeCount}):</strong> {(lastDiagnostics.retrievedKnowledgeTopics || []).join(', ')}</div>
                  )}
                  <div style={{ gridColumn: 'span 2' }}><strong>Context:</strong> <code>{JSON.stringify(lastDiagnostics.conversationContext)}</code></div>
                  {lastDiagnostics.errorDetails && (
                    <div style={{ gridColumn: 'span 2', color: '#dc2626' }}><strong>LLM Error (fallback used):</strong> {lastDiagnostics.errorDetails}</div>
                  )}
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
