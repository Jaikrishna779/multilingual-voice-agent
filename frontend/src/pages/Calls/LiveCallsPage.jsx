import React, { useEffect, useState } from 'react'
import { PhoneOff, UserCheck, RefreshCw } from 'lucide-react'
import api from '../../services/api'

export default function LiveCallsPage() {
  const [calls, setCalls] = useState([])
  const [msg, setMsg] = useState('')
  const [loading, setLoading] = useState(true)

  const load = () => {
    setLoading(true)
    api.get('/calls?activeOnly=true')
      .then((r) => setCalls(r.data))
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    load()
    const id = setInterval(load, 8000)
    return () => clearInterval(id)
  }, [])

  const endCall = async (id) => {
    await api.post(`/calls/${id}/end`, { reason: 'Ended from Live Calls monitor' })
    setMsg('Call terminated.')
    load()
  }

  const transfer = async (id) => {
    await api.post(`/calls/${id}/transfer`, {})
    setMsg('Call escalated to human representative.')
    load()
  }

  return (
    <div className="card">
      <div className="card-header">
        <h3 className="card-title">Active Live Calls ({calls.length})</h3>
        <button className="btn btn-outline btn-sm" onClick={load}><RefreshCw size={14} /> Refresh</button>
      </div>
      {msg && <div className="alert alert-success">{msg}</div>}
      {loading && calls.length === 0 ? <p>Loading live calls...</p> : calls.length === 0 ? (
        <div className="alert alert-info">No active calls right now. Start one from the <strong>Call Simulator</strong> or <strong>Outgoing Calls</strong> page.</div>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Call ID</th>
                <th>Customer Phone</th>
                <th>Business</th>
                <th>Direction</th>
                <th>Language</th>
                <th>Mode</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {calls.map((c) => (
                <tr key={c.id}>
                  <td><code>{c.callSid}</code></td>
                  <td>{c.customerPhone}</td>
                  <td><span className={`badge ${c.businessType === 'BANKING' ? 'badge-blue' : 'badge-purple'}`}>{c.businessType}</span></td>
                  <td>{c.direction}</td>
                  <td>{c.language}</td>
                  <td><span className="badge badge-amber">{c.modeLabel}</span></td>
                  <td><span className="badge badge-green">{c.status}</span></td>
                  <td style={{ display: 'flex', gap: 6 }}>
                    <button className="btn btn-warning btn-sm" onClick={() => transfer(c.id)}><UserCheck size={13} /> Escalate</button>
                    <button className="btn btn-danger btn-sm" onClick={() => endCall(c.id)}><PhoneOff size={13} /> End</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}

