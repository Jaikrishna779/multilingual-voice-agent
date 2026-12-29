import React, { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { PhoneCall, PhoneIncoming, PhoneOutgoing, CheckCircle2, PhoneMissed, Users, Landmark, Building2 } from 'lucide-react'
import api from '../../services/api'

export default function DashboardOverview() {
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    api.get('/dashboard/overview')
      .then((res) => setData(res.data))
      .catch((err) => setError(err.response?.data?.message || 'Failed to load dashboard overview'))
      .finally(() => setLoading(false))
  }, [])

  if (loading) return <div className="card">Loading overview metrics...</div>
  if (error) return <div className="alert alert-danger">{error}</div>

  const stats = [
    { label: 'Total Calls', value: data.totalCalls, icon: PhoneCall, bg: '#eff6ff', color: '#2563eb' },
    { label: 'Incoming Calls', value: data.incomingCalls, icon: PhoneIncoming, bg: '#ecfdf5', color: '#059669' },
    { label: 'Outgoing Calls', value: data.outgoingCalls, icon: PhoneOutgoing, bg: '#f5f3ff', color: '#7c3aed' },
    { label: 'Answered Calls', value: data.answeredCalls, icon: CheckCircle2, bg: '#ecfdf5', color: '#059669' },
    { label: 'Missed Calls', value: data.missedCalls, icon: PhoneMissed, bg: '#fef2f2', color: '#dc2626' },
    { label: 'Total Customers', value: data.totalCustomers, icon: Users, bg: '#fffbeb', color: '#d97706' },
    { label: 'Banking Enquiries', value: data.bankingEnquiries, icon: Landmark, bg: '#eff6ff', color: '#1d4ed8' },
    { label: 'Real Estate Enquiries', value: data.realEstateEnquiries, icon: Building2, bg: '#f5f3ff', color: '#6d28d9' },
  ]

  const langLabels = { 'en-IN': 'English', 'te-IN': 'Telugu', 'hi-IN': 'Hindi' }
  const maxLang = Math.max(1, ...Object.values(data.callsByLanguage || {}))

  return (
    <div>
      <div className="grid grid-4" style={{ marginBottom: 18 }}>
        {stats.map((s) => (
          <div key={s.label} className="card stat-card">
            <div>
              <div className="stat-label">{s.label}</div>
              <div className="stat-value">{s.value}</div>
            </div>
            <div className="stat-icon" style={{ background: s.bg, color: s.color }}>
              <s.icon size={20} />
            </div>
          </div>
        ))}
      </div>

      <div className="grid grid-2" style={{ marginBottom: 18 }}>
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Calls by Language</h3>
            <span className="badge badge-blue">te-IN · en-IN · hi-IN</span>
          </div>
          {Object.entries(data.callsByLanguage || {}).map(([code, count]) => (
            <div className="bar-row" key={code}>
              <span className="bar-label">{langLabels[code] || code}</span>
              <div className="bar-track">
                <div className="bar-fill" style={{
                  width: `${Math.round((count / maxLang) * 100)}%`,
                  background: code === 'te-IN' ? '#7c3aed' : code === 'hi-IN' ? '#d97706' : '#2563eb'
                }} />
              </div>
              <strong style={{ width: 28, textAlign: 'right', fontSize: '0.85rem' }}>{count}</strong>
            </div>
          ))}
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Quick Actions & Platform Snapshot</h3>
          </div>
          <div className="grid grid-2" style={{ marginBottom: 14 }}>
            <div style={{ padding: 12, background: '#f8fafc', borderRadius: 8, border: '1px solid #e2e8f0' }}>
              <div className="stat-label">Active Live Calls</div>
              <div style={{ fontSize: '1.3rem', fontWeight: 700 }}>{data.activeCalls}</div>
            </div>
            <div style={{ padding: 12, background: '#f8fafc', borderRadius: 8, border: '1px solid #e2e8f0' }}>
              <div className="stat-label">Listed Properties</div>
              <div style={{ fontSize: '1.3rem', fontWeight: 700 }}>{data.totalProperties}</div>
            </div>
            <div style={{ padding: 12, background: '#f8fafc', borderRadius: 8, border: '1px solid #e2e8f0' }}>
              <div className="stat-label">Open Complaints</div>
              <div style={{ fontSize: '1.3rem', fontWeight: 700 }}>{data.openComplaints}</div>
            </div>
            <div style={{ padding: 12, background: '#f8fafc', borderRadius: 8, border: '1px solid #e2e8f0' }}>
              <div className="stat-label">Site Visits Scheduled</div>
              <div style={{ fontSize: '1.3rem', fontWeight: 700 }}>{data.scheduledAppointments}</div>
            </div>
          </div>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <Link to="/simulator" className="btn btn-primary btn-sm">Launch Call Simulator</Link>
            <Link to="/calls/outgoing" className="btn btn-outline btn-sm">Place Outgoing Call</Link>
            <Link to="/real-estate" className="btn btn-outline btn-sm">Manage Properties</Link>
          </div>
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">Recent Call Activity</h3>
          <Link to="/calls/history" className="btn btn-outline btn-sm">View All</Link>
        </div>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Call ID</th>
                <th>Customer</th>
                <th>Direction</th>
                <th>Domain</th>
                <th>Language</th>
                <th>Status</th>
                <th>Duration</th>
              </tr>
            </thead>
            <tbody>
              {(data.recentCalls || []).map((c) => (
                <tr key={c.id}>
                  <td><code>{c.callSid}</code></td>
                  <td>{c.customerPhone}</td>
                  <td><span className={`badge ${c.direction === 'INCOMING' ? 'badge-green' : 'badge-purple'}`}>{c.direction}</span></td>
                  <td><span className={`badge ${c.businessType === 'BANKING' ? 'badge-blue' : 'badge-amber'}`}>{c.businessType}</span></td>
                  <td>{c.language}</td>
                  <td><span className={`badge ${c.status === 'COMPLETED' ? 'badge-green' : c.status === 'MISSED' ? 'badge-red' : 'badge-blue'}`}>{c.status}</span></td>
                  <td>{c.durationSeconds}s</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}

