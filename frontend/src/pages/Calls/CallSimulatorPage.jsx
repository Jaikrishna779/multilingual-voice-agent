import React, { useEffect, useRef, useState } from 'react'
import {
  Mic, MicOff, PhoneCall, PhoneOutgoing, PhoneOff, Send,
  ShieldCheck, UserCheck, Volume2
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

const SAMPLE_PROMPTS = {
  BANKING: [
    { label: 'Balance (Auth Gate)', text: 'I want to check my balance' },
    { label: 'Complete Auth', text: 'Authentication completed' },
    { label: 'Home Loan Rate', text: 'What is the home loan interest rate?' },
    { label: 'Telugu Branch Query', text: 'నాకు బ్రాంచ్ వివరాలు కావాలి' },
    { label: 'Hindi Complaint', text: 'मुझे अपने कार्ड की शिकायत दर्ज करनी है' },
    { label: 'Test OTP Block', text: 'My OTP is 456789' },
  ],
  REAL_ESTATE: [
    { label: 'Telugu 2BHK Start', text: 'నాకు ఒక 2BHK ఫ్లాట్ కావాలి.' },
    { label: 'Switch to EN Location', text: 'I am looking in Kukatpally.' },
    { label: 'Set Budget 60L', text: 'My budget is 60 lakhs' },
    { label: 'Schedule Site Visit', text: 'I want to schedule a site visit tomorrow' },
    { label: 'Hindi Villa Query', text: 'मुझे कोंपल्ली में विला चाहिए बजट 1.7 करोड़' },
  ],
}

export default function CallSimulatorPage() {
  const [config, setConfig] = useState({
    businessType: 'REAL_ESTATE',
    language: 'en-IN',
    customerPhone: '+919848000201',
    customerName: 'Srinivas Rao',
    purpose: '2BHK apartment enquiry',
    manualLanguageOverride: false,
  })
  const [voiceSettings, setVoiceSettings] = useState({
    'te-IN': { rate: LANGUAGE_DEFAULTS['te-IN'].rate, pitch: 1.0, volume: 1.0, voiceURI: '' },
    'en-IN': { rate: LANGUAGE_DEFAULTS['en-IN'].rate, pitch: 1.0, volume: 1.0, voiceURI: '' },
    'hi-IN': { rate: LANGUAGE_DEFAULTS['hi-IN'].rate, pitch: 1.0, volume: 1.0, voiceURI: '' },
  })
  const [activeCall, setActiveCall] = useState(null)
  const [messages, setMessages] = useState([])
  const [input, setInput] = useState('')
  const [listening, setListening] = useState(false)
  const [autoSpeak, setAutoSpeak] = useState(true)
  const [isSpeaking, setIsSpeaking] = useState(false)
  const [activeVoiceInfo, setActiveVoiceInfo] = useState({ name: 'None', lang: '-', source: 'IDLE' })
  const [audioFormat, setAudioFormat] = useState('mp3')
  const [ttsStatus, setTtsStatus] = useState(null)
  const [statusNote, setStatusNote] = useState('')
  const [voiceWarning, setVoiceWarning] = useState('')
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)
  const [voiceList, setVoiceList] = useState([])
  const [voicesLoaded, setVoicesLoaded] = useState(false)
  const [lastDiagnostics, setLastDiagnostics] = useState(null)
  const [showDiagnostics, setShowDiagnostics] = useState(false)
  const recognitionRef = useRef(null)
  const chatEndRef = useRef(null)

  useEffect(() => {
    let mounted = true
    const refreshVoices = () => {
      if (!mounted) return
      const v = getLoadedVoices()
      setVoiceList(v)
      setVoicesLoaded(true)
    }
    if (isSpeechSynthesisSupported()) {
      waitForVoices(2000).then((v) => {
        if (!mounted) return
        setVoiceList(v)
        setVoicesLoaded(true)
      })
      window.speechSynthesis.addEventListener?.('voiceschanged', refreshVoices)
    } else {
      setVoicesLoaded(true)
    }
    api.get('/ai/voice/status').then((r) => { if (mounted) setTtsStatus(r.data) }).catch(() => {})

    return () => {
      mounted = false
      window.speechSynthesis?.removeEventListener?.('voiceschanged', refreshVoices)
      if (recognitionRef.current) {
        try { recognitionRef.current.stop() } catch {}
      }
      stopAllSpeech()
    }
  }, [])

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages])

  const availability = getLanguageAvailability(voiceList)
  const currentLang = normalizeLangCode(config.language)

  const handleLanguageChange = (newLang) => {
    stopAllSpeech()
    setIsSpeaking(false)
    setVoiceWarning('')
    setConfig((prev) => ({ ...prev, language: newLang }))
    if (ttsStatus?.sarvamConfigured) {
      const speaker = ttsStatus.configuredSpeakers?.[newLang] || ttsStatus.sarvamModel
      setStatusNote(`Language switched to ${newLang}. Sarvam AI Neural TTS (${speaker}) is ready!`)
      return
    }
    const match = selectBestVoice(getLoadedVoices(), newLang, voiceSettings[newLang]?.voiceURI)
    if (match.compatible && match.voice) {
      setStatusNote(`Language switched to ${newLang}. Selected browser voice: ${match.voice.name} (${match.voice.lang})`)
    } else {
      setVoiceWarning(`No compatible ${newLang} voice is installed in this browser/OS. Text replies remain visible, and English voice fallback is blocked.`)
    }
  }

  const speakText = async (text, requestedLang, { force = false } = {}) => {
    if ((!autoSpeak && !force) || !text) return
    const lang = normalizeLangCode(requestedLang || currentLang)
    const prefs = voiceSettings[lang] || LANGUAGE_DEFAULTS[lang]
    setVoiceWarning('')
    stopAllSpeech()
    setIsSpeaking(false)

    // 1. Call backend Sarvam AI TTS (bulbul:v4-flash) when configured, or always for Telugu when no local voice exists
    const shouldCallBackendTts =
      Boolean(ttsStatus?.sarvamConfigured) ||
      Boolean(ttsStatus?.openAiTtsConfigured) ||
      !availability[lang]?.available ||
      lang === 'te-IN'

    if (shouldCallBackendTts) {
      try {
        const { data } = await api.post(`/ai/voice/synthesize?format=${audioFormat}&pace=${prefs.rate}`, {
          text,
          language: lang,
        })
        if (!data.browserTtsFallback && data.audioBase64) {
          setActiveVoiceInfo({ name: data.voice || data.providerMode, lang: data.language || lang, source: `${data.providerMode} (${data.mimeType})` })
          setStatusNote(data.message)
          playAudioBase64(data.audioBase64, data.mimeType || (audioFormat === 'wav' ? 'audio/wav' : 'audio/mpeg'), {
            volume: prefs.volume,
            onStart: () => setIsSpeaking(true),
            onEnd: () => setIsSpeaking(false),
            onError: (msg) => { setIsSpeaking(false); setVoiceWarning(msg) },
          })
          return
        }
        if (data.providerMode === 'SARVAM_TTS_ERROR' || data.providerMode === 'TTS_ERROR') {
          setVoiceWarning(`${data.providerMode}: ${data.message}`)
          setActiveVoiceInfo({ name: data.voice || '-', lang, source: data.providerMode })
          if (!availability[lang]?.available) return
        } else if (data.message) {
          setStatusNote(data.message)
        }
      } catch (err) {
        const msg = err.response?.data?.message || 'Backend TTS request failed.'
        setVoiceWarning(msg)
        if (!availability[lang]?.available) return
      }
    }

    // 2. Strict browser speechSynthesis (NEVER falls back to English for Telugu/Hindi)
    const result = await speakWithBrowserTts(text, {
      language: lang,
      voiceURI: prefs.voiceURI,
      rate: prefs.rate,
      pitch: prefs.pitch,
      volume: prefs.volume,
      onStart: (voice) => {
        setIsSpeaking(true)
        setActiveVoiceInfo({ name: voice.name, lang: voice.lang, source: 'BROWSER_TTS' })
      },
      onEnd: () => setIsSpeaking(false),
      onBlocked: ({ message }) => {
        setIsSpeaking(false)
        setActiveVoiceInfo({ name: 'No compatible voice', lang, source: 'BLOCKED_NO_FALLBACK' })
        setVoiceWarning(message)
      },
      onError: (msg) => {
        setIsSpeaking(false)
        setError(msg)
      },
    })
    if (result.started && result.voice) {
      setActiveVoiceInfo({ name: result.voice.name, lang: result.voice.lang, source: `BROWSER_TTS (${result.matchType})` })
    }
  }

  const startCall = async (direction) => {
    stopAllSpeech()
    setIsSpeaking(false)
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
      setActiveCall(data.call)
      setMessages(data.messages || [])
      setStatusNote(`Simulated ${direction} call started in MOCK_SIMULATOR mode (no real phone line).`)
      if (data.messages?.[0]?.content) {
        speakText(data.messages[0].content, data.call.language)
      }
    } catch (e) {
      setError(e.response?.data?.message || 'Failed to start simulated call')
    }
  }

  const sendMessage = async (textOverride) => {
    const text = (textOverride !== undefined ? textOverride : input).trim()
    if (!activeCall || !text) return
    stopAllSpeech()
    setIsSpeaking(false)
    setError(''); setSending(true)
    if (textOverride === undefined) setInput('')

    const tempCustomerMsg = { id: `tmp-${Date.now()}`, role: 'CUSTOMER', language: config.language, content: text }
    setMessages((prev) => [...prev, tempCustomerMsg])

    try {
      const { data } = await api.post('/ai/chat', {
        callId: activeCall.id,
        message: text,
        businessType: activeCall.businessType,
        preferredLanguage: config.language,
        manualLanguageOverride: config.manualLanguageOverride,
        customerPhone: activeCall.customerPhone,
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
        setStatusNote(`Language switched to ${data.responseLanguage}. Updating voice selection.`)
      }
      if (data.requiresHumanTransfer) {
        setActiveCall((prev) => ({ ...prev, status: 'TRANSFERRED' }))
      }
      if (data.shouldEndCall) {
        setActiveCall((prev) => ({ ...prev, status: 'COMPLETED' }))
      }
      speakText(data.reply, data.responseLanguage)
    } catch (e) {
      setError(e.response?.data?.message || 'Failed to send message to AI engine')
    } finally {
      setSending(false)
    }
  }

  const toggleMic = () => {
    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition
    if (!SpeechRec) {
      setError('Browser Web Speech API is not supported in this browser. Please use Chrome/Edge or type messages below.')
      return
    }
    if (listening && recognitionRef.current) {
      recognitionRef.current.stop()
      setListening(false)
      return
    }
    stopAllSpeech()
    setIsSpeaking(false)
    const rec = new SpeechRec()
    rec.lang = currentLang
    rec.interimResults = false
    rec.maxAlternatives = 1
    rec.onstart = () => { setListening(true); setError('') }
    rec.onresult = (event) => {
      const transcript = event.results[0][0].transcript
      setInput(transcript)
      sendMessage(transcript)
    }
    rec.onerror = (event) => {
      setError(`Microphone recognition error: ${event.error}`)
      setListening(false)
    }
    rec.onend = () => setListening(false)
    recognitionRef.current = rec
    rec.start()
  }

  const verifyBankingAuth = async () => {
    if (!activeCall) return
    await api.post(`/calls/${activeCall.id}/verify-auth`)
    setActiveCall((prev) => ({ ...prev, authVerified: true }))
    setStatusNote('Simulated secure customer authentication marked VERIFIED.')
  }

  const transferHuman = async () => {
    if (!activeCall) return
    stopAllSpeech()
    setIsSpeaking(false)
    await api.post(`/calls/${activeCall.id}/transfer`, {})
    setActiveCall((prev) => ({ ...prev, status: 'TRANSFERRED' }))
    setStatusNote('Call transferred to human representative.')
  }

  const endCall = async () => {
    if (!activeCall) return
    stopAllSpeech()
    setIsSpeaking(false)
    await api.post(`/calls/${activeCall.id}/end`, { reason: 'Ended in Local Call Simulator' })
    setActiveCall((prev) => ({ ...prev, status: 'COMPLETED' }))
    setStatusNote('Call ended and saved to Call History.')
  }

  return (
    <div>
      {error && <div className="alert alert-danger">{error}</div>}
      {voiceWarning && <div className="alert alert-danger"><strong>Voice Notice:</strong> {voiceWarning}</div>}
      {statusNote && <div className="alert alert-info">{statusNote}</div>}

      <div className="grid grid-3" style={{ alignItems: 'start', marginBottom: 18 }}>
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Call Controls</h3>
            {activeCall && <span className={`badge ${activeCall.status === 'IN_PROGRESS' ? 'badge-green' : 'badge-gray'}`}>{activeCall.status}</span>}
          </div>

          <div className="form-group">
            <label>Business Domain</label>
            <select className="select" value={config.businessType} disabled={activeCall?.status === 'IN_PROGRESS'}
              onChange={(e) => {
                const biz = e.target.value
                setConfig({
                  ...config,
                  businessType: biz,
                  customerPhone: biz === 'BANKING' ? '+919848000101' : '+919848000201',
                  customerName: biz === 'BANKING' ? 'Ramesh Kumar' : 'Srinivas Rao',
                  purpose: biz === 'BANKING' ? 'Account & loan enquiry' : '2BHK apartment enquiry',
                })
              }}>
              <option value="BANKING">ABC Bank (Banking)</option>
              <option value="REAL_ESTATE">ABC Properties (Real Estate)</option>
            </select>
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

          <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: '0.8rem', marginBottom: 12 }}>
            <input type="checkbox" checked={autoSpeak} onChange={(e) => setAutoSpeak(e.target.checked)} />
            <Volume2 size={14} /> Speak AI responses aloud
          </label>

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
              {activeCall.businessType === 'BANKING' && (
                <button className="btn btn-outline btn-sm" onClick={verifyBankingAuth} disabled={activeCall.authVerified}>
                  <ShieldCheck size={14} /> {activeCall.authVerified ? 'Auth Verified' : 'Simulate Bank Auth'}
                </button>
              )}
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
          <div className="card-header">
            <h3 className="card-title">
              {activeCall ? `Live Call: ${activeCall.callSid} (${activeCall.businessType})` : 'Conversation Window'}
            </h3>
            <div style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
              {isSpeaking && <span className="badge badge-green">Speaking...</span>}
              {activeCall && <span className="badge badge-blue">{activeCall.modeLabel}</span>}
            </div>
          </div>

          <div className="chat-window">
            {messages.length === 0 && (
              <div style={{ margin: 'auto', textAlign: 'center', color: '#64748b' }}>
                Click <strong>Start Incoming</strong> or <strong>Start Outgoing</strong> to begin a simulated multilingual voice call.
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
            <div ref={chatEndRef} />
          </div>

          {activeCall && activeCall.status === 'IN_PROGRESS' && (
            <>
              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginTop: 10 }}>
                {(SAMPLE_PROMPTS[activeCall.businessType] || []).map((p) => (
                  <button key={p.label} className="btn btn-outline btn-sm" disabled={sending} onClick={() => sendMessage(p.text)}>
                    {p.label}
                  </button>
                ))}
                <button className="btn btn-outline btn-sm" disabled={sending} onClick={() => sendMessage('[silence]')}>
                  Test Silence
                </button>
              </div>

              <div style={{ display: 'flex', gap: 8, marginTop: 12 }}>
                <button className={`btn ${listening ? 'btn-danger' : 'btn-outline'}`} onClick={toggleMic} title="Speak via microphone">
                  {listening ? <MicOff size={16} /> : <Mic size={16} />}
                  {listening ? 'Listening...' : 'Speak'}
                </button>
                <input
                  className="input"
                  placeholder="Type or speak in English, తెలుగు, or हिंदी..."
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
