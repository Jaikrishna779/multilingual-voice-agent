import React, { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import api from '../../services/api'

export default function OutgoingCallPage() {
  const navigate = useNavigate()
  const [agents, setAgents] = useState([])
  const [consents, setConsents] = useState([])
  const [form, setForm] = useState({
    customerPhone: '+919848000201',
    customerName: 'Srinivas Rao',
    businessType: 'REAL_ESTATE',
    language: 'en-IN',
    agentId: '',
    purpose: 'Follow up on 2BHK Kukatpally enquiry',
    provider: 'SIMULATOR',
    simulatorMode: true,
    consentVerified: true,
  })
  const [consentForm, setConsentForm] = useState({
    phoneNumber: '',
    businessType: 'REAL_ESTATE',
    consentGiven: true,
    doNotCall: false,
    consentSource: 'ADMIN_UI',
    notes: '',
  })
  const [msg, setMsg] = useState('')
  const [err, setErr] = useState('')

  const load = () => {
    api.get('/agents').then((r) => setAgents(r.data))
    api.get('/calls/consents').then((r) => setConsents(r.data))
  }

  useEffect(() => { load() }, [])

  const placeCall = async (e) => {
    e.preventDefault(); setMsg(''); setErr('')
    try {
      const payload = { ...form, agentId: form.agentId ? Number(form.agentId) : null }
      const { data } = await api.post('/calls/outgoing', payload)
      setMsg(`Outgoing call created: ${data.call.callSid} (${data.call.modeLabel})`)
    } catch (e2) {
      setErr(e2.response?.data?.message || 'Outgoing call blocked or failed')
    }
  }

  const saveConsent = async (e) => {
    e.preventDefault(); setMsg(''); setErr('')
    try {
      await api.post('/calls/consents', consentForm)
      setMsg('Consent / Do-Not-Call record updated.')
      setConsentForm({ ...consentForm, phoneNumber: '', notes: '' })
      load()
    } catch (e2) {
      setErr(e2.response?.data?.message || 'Failed to save consent')
    }
  }

  return (
    <div>
      {msg && <div className="alert alert-success">{msg}</div>}
      {err && <div className="alert alert-danger">{err}</div>}

      <div className="grid grid-2" style={{ marginBottom: 18 }}>
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Initiate Outgoing Call</h3>
            <button className="btn btn-outline btn-sm" onClick={() => navigate('/simulator')}>Open Voice Simulator</button>
          </div>
          <form onSubmit={placeCall}>
            <div className="grid grid-2">
              <div className="form-group">
                <label>Customer Phone</label>
                <input className="input" value={form.customerPhone} onChange={(e) => setForm({ ...form, customerPhone: e.target.value })} required />
              </div>
              <div className="form-group">
                <label>Customer Name</label>
                <input className="input" value={form.customerName} onChange={(e) => setForm({ ...form, customerName: e.target.value })} />
              </div>
            </div>
            <div className="grid grid-3">
              <div className="form-group">
                <label>Domain</label>
                <select className="select" value={form.businessType} onChange={(e) => setForm({ ...form, businessType: e.target.value })}>
                  <option value="REAL_ESTATE">Real Estate</option>
                  <option value="BANKING">Banking</option>
                </select>
              </div>
              <div className="form-group">
                <label>Language</label>
                <select className="select" value={form.language} onChange={(e) => setForm({ ...form, language: e.target.value })}>
                  <option value="en-IN">English</option>
                  <option value="te-IN">Telugu</option>
                  <option value="hi-IN">Hindi</option>
                </select>
              </div>
              <div className="form-group">
                <label>AI Agent</label>
                <select className="select" value={form.agentId} onChange={(e) => setForm({ ...form, agentId: e.target.value })}>
                  <option value="">Auto-select active</option>
                  {agents.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
                </select>
              </div>
            </div>
            <div className="form-group">
              <label>Call Purpose</label>
              <input className="input" value={form.purpose} onChange={(e) => setForm({ ...form, purpose: e.target.value })} required />
            </div>
            <div className="form-group">
              <label>Telephony Provider</label>
              <select className="select" value={form.provider} onChange={(e) => setForm({ ...form, provider: e.target.value, simulatorMode: e.target.value === 'SIMULATOR' })}>
                <option value="SIMULATOR">Local Simulator (Mock - Recommended)</option>
                <option value="TWILIO">Twilio (Requires Credentials + Consent)</option>
                <option value="EXOTEL">Exotel (Requires Credentials + Consent)</option>
              </select>
            </div>
            <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: '0.82rem', marginBottom: 12 }}>
              <input type="checkbox" checked={form.consentVerified} onChange={(e) => setForm({ ...form, consentVerified: e.target.checked })} />
              I confirm customer consent is verified and not opted out.
            </label>
            <button className="btn btn-primary" type="submit">Initiate Outgoing Call</button>
          </form>
        </div>

        <div className="card">
          <div className="card-header"><h3 className="card-title">Add / Update Consent or Do-Not-Call</h3></div>
          <form onSubmit={saveConsent}>
            <div className="grid grid-2">
              <div className="form-group">
                <label>Phone Number</label>
                <input className="input" placeholder="+919848000555" value={consentForm.phoneNumber}
                  onChange={(e) => setConsentForm({ ...consentForm, phoneNumber: e.target.value })} required />
              </div>
              <div className="form-group">
                <label>Domain</label>
                <select className="select" value={consentForm.businessType}
                  onChange={(e) => setConsentForm({ ...consentForm, businessType: e.target.value })}>
                  <option value="REAL_ESTATE">Real Estate</option>
                  <option value="BANKING">Banking</option>
                </select>
              </div>
            </div>
            <div style={{ display: 'flex', gap: 18, marginBottom: 12 }}>
              <label style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: '0.84rem' }}>
                <input type="checkbox" checked={consentForm.consentGiven}
                  onChange={(e) => setConsentForm({ ...consentForm, consentGiven: e.target.checked, doNotCall: e.target.checked ? false : consentForm.doNotCall })} />
                Consent Given
              </label>
              <label style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: '0.84rem', color: '#dc2626' }}>
                <input type="checkbox" checked={consentForm.doNotCall}
                  onChange={(e) => setConsentForm({ ...consentForm, doNotCall: e.target.checked, consentGiven: e.target.checked ? false : consentForm.consentGiven })} />
                Do Not Call (Opt-Out)
              </label>
            </div>
            <div className="form-group">
              <label>Notes / Source</label>
              <input className="input" placeholder="e.g., Web enquiry form" value={consentForm.notes}
                onChange={(e) => setConsentForm({ ...consentForm, notes: e.target.value })} />
            </div>
            <button className="btn btn-outline" type="submit">Save Consent Record</button>
          </form>
        </div>
      </div>

      <div className="card">
        <div className="card-header"><h3 className="card-title">Consent & DNC Registry</h3></div>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Phone</th><th>Domain</th><th>Consent</th><th>DNC</th><th>Source</th><th>Notes</th></tr></thead>
            <tbody>
              {consents.map((c) => (
                <tr key={c.id}>
                  <td>{c.phoneNumber}</td>
                  <td>{c.businessType}</td>
                  <td><span className={`badge ${c.consentGiven ? 'badge-green' : 'badge-gray'}`}>{c.consentGiven ? 'YES' : 'NO'}</span></td>
                  <td><span className={`badge ${c.doNotCall ? 'badge-red' : 'badge-green'}`}>{c.doNotCall ? 'BLOCKED' : 'ALLOWED'}</span></td>
                  <td>{c.consentSource}</td>
                  <td>{c.notes}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}

