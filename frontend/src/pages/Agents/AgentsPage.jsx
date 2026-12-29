import React, { useEffect, useState } from 'react'
import api from '../../services/api'

export default function AgentsPage() {
  const [agents, setAgents] = useState([])
  const [editing, setEditing] = useState(null)
  const [msg, setMsg] = useState('')
  const [err, setErr] = useState('')

  const load = () => api.get('/agents').then((r) => setAgents(r.data)).catch((e) => setErr(e.message))

  useEffect(() => { load() }, [])

  const toggleAgent = async (a) => {
    setMsg(''); setErr('')
    try {
      await api.put(`/agents/${a.id}`, {
        name: a.name,
        businessType: a.businessType,
        description: a.description,
        defaultLanguage: a.defaultLanguage,
        supportedLanguages: a.supportedLanguages,
        voiceName: a.voiceName,
        greetingEn: a.greetingEn,
        greetingTe: a.greetingTe,
        greetingHi: a.greetingHi,
        systemPromptOverride: a.systemPromptOverride,
        temperature: a.temperature,
        maxTokens: a.maxTokens,
        enabled: !a.enabled,
      })
      setMsg(`${a.name} ${a.enabled ? 'disabled' : 'enabled'}.`)
      load()
    } catch (e) {
      setErr(e.response?.data?.message || 'Failed to update agent')
    }
  }

  const saveEdit = async (e) => {
    e.preventDefault()
    setMsg(''); setErr('')
    try {
      await api.put(`/agents/${editing.id}`, editing)
      setMsg(`Saved configuration for ${editing.name}`)
      setEditing(null)
      load()
    } catch (e2) {
      setErr(e2.response?.data?.message || 'Save failed')
    }
  }

  return (
    <div>
      {msg && <div className="alert alert-success">{msg}</div>}
      {err && <div className="alert alert-danger">{err}</div>}

      <div className="grid grid-2" style={{ marginBottom: 18 }}>
        {agents.map((a) => (
          <div className="card" key={a.id}>
            <div className="card-header">
              <div>
                <h3 className="card-title">{a.name}</h3>
                <div style={{ fontSize: '0.78rem', color: '#64748b' }}><code>{a.agentCode}</code> · {a.businessName}</div>
              </div>
              <span className={`badge ${a.enabled ? 'badge-green' : 'badge-red'}`}>
                {a.enabled ? 'ENABLED' : 'DISABLED'}
              </span>
            </div>
            <p style={{ fontSize: '0.86rem', color: '#475569', marginBottom: 12 }}>{a.description}</p>
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginBottom: 12 }}>
              <span className={`badge ${a.businessType === 'BANKING' ? 'badge-blue' : 'badge-purple'}`}>{a.businessType}</span>
              <span className="badge badge-gray">Default: {a.defaultLanguage}</span>
              <span className="badge badge-gray">Voice: {a.voiceName}</span>
              <span className="badge badge-amber">Languages: {a.supportedLanguages}</span>
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button className={`btn btn-sm ${a.enabled ? 'btn-danger' : 'btn-success'}`} onClick={() => toggleAgent(a)}>
                {a.enabled ? 'Disable Agent' : 'Enable Agent'}
              </button>
              <button className="btn btn-outline btn-sm" onClick={() => setEditing({ ...a })}>Configure</button>
            </div>
          </div>
        ))}
      </div>

      {editing && (
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Edit Agent: {editing.name}</h3>
            <button className="btn btn-outline btn-sm" onClick={() => setEditing(null)}>Close</button>
          </div>
          <form onSubmit={saveEdit}>
            <div className="grid grid-3">
              <div className="form-group">
                <label>Agent Name</label>
                <input className="input" value={editing.name} onChange={(e) => setEditing({ ...editing, name: e.target.value })} required />
              </div>
              <div className="form-group">
                <label>Default Language</label>
                <select className="select" value={editing.defaultLanguage} onChange={(e) => setEditing({ ...editing, defaultLanguage: e.target.value })}>
                  <option value="en-IN">English (en-IN)</option>
                  <option value="te-IN">Telugu (te-IN)</option>
                  <option value="hi-IN">Hindi (hi-IN)</option>
                </select>
              </div>
              <div className="form-group">
                <label>Voice Name</label>
                <input className="input" value={editing.voiceName || ''} onChange={(e) => setEditing({ ...editing, voiceName: e.target.value })} />
              </div>
            </div>
            <div className="form-group">
              <label>English Greeting</label>
              <textarea className="textarea" value={editing.greetingEn || ''} onChange={(e) => setEditing({ ...editing, greetingEn: e.target.value })} />
            </div>
            <div className="form-group">
              <label>Telugu Greeting (తెలుగు)</label>
              <textarea className="textarea" value={editing.greetingTe || ''} onChange={(e) => setEditing({ ...editing, greetingTe: e.target.value })} />
            </div>
            <div className="form-group">
              <label>Hindi Greeting (हिंदी)</label>
              <textarea className="textarea" value={editing.greetingHi || ''} onChange={(e) => setEditing({ ...editing, greetingHi: e.target.value })} />
            </div>
            <button className="btn btn-primary" type="submit">Save Agent Configuration</button>
          </form>
        </div>
      )}
    </div>
  )
}

