import React, { useEffect, useState } from 'react'
import api from '../../services/api'

export default function CallHistoryPage() {
  const [calls, setCalls] = useState([])
  const [filters, setFilters] = useState({ businessType: '', direction: '', language: '', status: '' })
  const [search, setSearch] = useState('')
  const [detail, setDetail] = useState(null)

  const load = () => {
    const params = {}
    Object.entries(filters).forEach(([k, v]) => { if (v) params[k] = v })
    api.get('/calls', { params }).then((r) => setCalls(r.data))
  }

  useEffect(() => { load() }, [filters])

  const filtered = calls.filter((c) =>
    !search ||
    c.callSid.toLowerCase().includes(search.toLowerCase()) ||
    c.customerPhone.toLowerCase().includes(search.toLowerCase()) ||
    (c.callResult || '').toLowerCase().includes(search.toLowerCase())
  )

  const viewTranscript = async (id) => {
    const { data } = await api.get(`/calls/${id}`)
    setDetail(data)
  }

  return (
    <div>
      <div className="card" style={{ marginBottom: 18 }}>
        <div className="toolbar">
          <input className="input" style={{ maxWidth: 240 }} placeholder="Search Call ID or phone..."
            value={search} onChange={(e) => setSearch(e.target.value)} />
          <select className="select" style={{ maxWidth: 160 }} value={filters.businessType}
            onChange={(e) => setFilters({ ...filters, businessType: e.target.value })}>
            <option value="">All Domains</option>
            <option value="BANKING">Banking</option>
            <option value="REAL_ESTATE">Real Estate</option>
          </select>
          <select className="select" style={{ maxWidth: 150 }} value={filters.direction}
            onChange={(e) => setFilters({ ...filters, direction: e.target.value })}>
            <option value="">All Directions</option>
            <option value="INCOMING">Incoming</option>
            <option value="OUTGOING">Outgoing</option>
          </select>
          <select className="select" style={{ maxWidth: 140 }} value={filters.language}
            onChange={(e) => setFilters({ ...filters, language: e.target.value })}>
            <option value="">All Languages</option>
            <option value="en-IN">English</option>
            <option value="te-IN">Telugu</option>
            <option value="hi-IN">Hindi</option>
          </select>
          <select className="select" style={{ maxWidth: 160 }} value={filters.status}
            onChange={(e) => setFilters({ ...filters, status: e.target.value })}>
            <option value="">All Statuses</option>
            <option value="COMPLETED">Completed</option>
            <option value="IN_PROGRESS">In Progress</option>
            <option value="TRANSFERRED">Transferred</option>
            <option value="MISSED">Missed</option>
          </select>
        </div>

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Call ID</th>
                <th>Phone</th>
                <th>Direction</th>
                <th>Domain</th>
                <th>Language</th>
                <th>Date</th>
                <th>Duration</th>
                <th>Status</th>
                <th>Result</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((c) => (
                <tr key={c.id}>
                  <td><code>{c.callSid}</code></td>
                  <td>{c.customerPhone}</td>
                  <td><span className={`badge ${c.direction === 'INCOMING' ? 'badge-green' : 'badge-purple'}`}>{c.direction}</span></td>
                  <td>{c.businessType}</td>
                  <td>{c.language}</td>
                  <td style={{ fontSize: '0.78rem' }}>{c.createdAt ? new Date(c.createdAt).toLocaleString() : '-'}</td>
                  <td>{c.durationSeconds}s</td>
                  <td><span className={`badge ${c.status === 'COMPLETED' ? 'badge-green' : c.status === 'MISSED' ? 'badge-red' : 'badge-blue'}`}>{c.status}</span></td>
                  <td style={{ maxWidth: 220, fontSize: '0.78rem', color: '#475569' }}>{c.callResult || c.purpose || '-'}</td>
                  <td><button className="btn btn-outline btn-sm" onClick={() => viewTranscript(c.id)}>Transcript</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {detail && (
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Transcript: {detail.call.callSid}</h3>
            <button className="btn btn-outline btn-sm" onClick={() => setDetail(null)}>Close</button>
          </div>
          {detail.messages.length === 0 ? (
            <p style={{ color: '#64748b' }}>No conversation messages recorded for this call.</p>
          ) : (
            <div className="chat-window" style={{ height: 280 }}>
              {detail.messages.map((m) => (
                <div key={m.id} className={`bubble ${m.role === 'CUSTOMER' ? 'bubble-customer' : 'bubble-assistant'}`}>
                  <div>{m.content}</div>
                  <div className="bubble-meta">
                    <span>{m.role}</span>
                    <span>{m.language}</span>
                    {m.detectedIntent && <span>intent: {m.detectedIntent}</span>}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  )
}

