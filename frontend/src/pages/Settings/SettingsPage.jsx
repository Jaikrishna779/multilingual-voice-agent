import React, { useEffect, useState } from 'react'
import api from '../../services/api'

export default function SettingsPage() {
  const [settings, setSettings] = useState(null)
  const [logs, setLogs] = useState([])
  const [testResult, setTestResult] = useState(null)

  useEffect(() => {
    api.get('/dashboard/settings').then((r) => setSettings(r.data))
    api.get('/dashboard/audit-logs').then((r) => setLogs(r.data)).catch(() => {})
  }, [])

  const runTest = async (target) => {
    const { data } = await api.post('/dashboard/test-connection', { target })
    setTestResult(data)
  }

  if (!settings) return <div className="card">Loading settings...</div>

  return (
    <div>
      <div className="alert alert-info">{settings.securityNotice}</div>
      {testResult && (
        <div className={`alert ${testResult.ok ? 'alert-success' : 'alert-warning'}`}>
          <strong>Test ({testResult.target}):</strong> {testResult.message}
        </div>
      )}

      <div className="grid grid-2" style={{ marginBottom: 18 }}>
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">AI Provider Status</h3>
            <span className={`badge ${settings.ai.openAiConfigured ? 'badge-green' : 'badge-amber'}`}>{settings.ai.mode}</span>
          </div>
          <p style={{ fontSize: '0.85rem', marginBottom: 6 }}>Chat Model: <code>{settings.ai.model}</code></p>
          <p style={{ fontSize: '0.85rem', marginBottom: 6 }}>STT Model: <code>{settings.ai.sttModel}</code></p>
          <p style={{ fontSize: '0.85rem', marginBottom: 12 }}>TTS Model / Voice: <code>{settings.ai.ttsModel}</code> / <code>{settings.ai.ttsVoice}</code></p>
          <button className="btn btn-outline btn-sm" onClick={() => runTest('openai')}>Test OpenAI Status</button>
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Multilingual Support Notes</h3>
          </div>
          {settings.languages.map((l) => (
            <div key={l.code} style={{ marginBottom: 10, paddingBottom: 8, borderBottom: '1px solid #e2e8f0' }}>
              <div style={{ fontWeight: 600, fontSize: '0.86rem' }}>{l.name} <code>{l.code}</code></div>
              <div style={{ fontSize: '0.78rem', color: '#64748b' }}>{l.note}</div>
            </div>
          ))}
        </div>
      </div>

      <div className="card" style={{ marginBottom: 18 }}>
        <div className="card-header">
          <h3 className="card-title">Telephony Providers & Capabilities</h3>
          <span className="badge badge-blue">Active: {settings.telephony.activeProvider}</span>
        </div>
        <div className="grid grid-3">
          {settings.telephony.providers.map((p) => (
            <div key={p.provider} style={{ padding: 14, border: '1px solid #e2e8f0', borderRadius: 10, background: '#f8fafc' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 6 }}>
                <strong>{p.provider}</strong>
                <span className={`badge ${p.configured ? 'badge-green' : 'badge-amber'}`}>{p.configured ? 'READY' : 'UNCONFIGURED'}</span>
              </div>
              <p style={{ fontSize: '0.78rem', color: '#475569', marginBottom: 8 }}>{p.notes}</p>
              <button className="btn btn-outline btn-sm" onClick={() => runTest(p.provider.toLowerCase())}>Check Adapter</button>
            </div>
          ))}
        </div>
      </div>

      <div className="card">
        <h3 className="card-title" style={{ marginBottom: 10 }}>Recent Security & Audit Logs</h3>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Resource</th><th>Domain</th><th>Details</th></tr></thead>
            <tbody>
              {logs.map((l) => (
                <tr key={l.id}>
                  <td style={{ fontSize: '0.76rem' }}>{l.createdAt ? new Date(l.createdAt).toLocaleString() : '-'}</td>
                  <td>{l.actor}</td>
                  <td><code style={{ fontSize: '0.76rem' }}>{l.action}</code></td>
                  <td>{l.resourceType}:{l.resourceId}</td>
                  <td>{l.businessType || '-'}</td>
                  <td style={{ fontSize: '0.78rem' }}>{l.details}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}

