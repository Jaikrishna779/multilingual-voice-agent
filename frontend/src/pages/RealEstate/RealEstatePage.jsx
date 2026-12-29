import React, { useEffect, useState } from 'react'
import api from '../../services/api'

export default function RealEstatePage() {
  const [tab, setTab] = useState('properties')
  const [properties, setProperties] = useState([])
  const [leads, setLeads] = useState([])
  const [appointments, setAppointments] = useState([])
  const [filters, setFilters] = useState({ location: '', propertyType: '' })
  const [propForm, setPropForm] = useState({
    title: '', propertyType: '2BHK', bedrooms: 2, areaSqft: 1200, location: 'Kukatpally',
    priceInr: 6000000, unitsAvailable: 4, amenities: 'Lift, Parking, Gym', reraId: '', possessionDate: 'Ready to Move'
  })
  const [msg, setMsg] = useState('')

  const load = () => {
    const params = {}
    if (filters.location) params.location = filters.location
    if (filters.propertyType) params.propertyType = filters.propertyType
    api.get('/properties', { params }).then((r) => setProperties(r.data))
    api.get('/property-leads').then((r) => setLeads(r.data))
    api.get('/appointments').then((r) => setAppointments(r.data))
  }

  useEffect(() => { load() }, [filters])

  const addProperty = async (e) => {
    e.preventDefault()
    await api.post('/properties', { ...propForm, bedrooms: Number(propForm.bedrooms), areaSqft: Number(propForm.areaSqft), priceInr: Number(propForm.priceInr), unitsAvailable: Number(propForm.unitsAvailable) })
    setMsg('Property added to database.')
    setPropForm({ ...propForm, title: '', reraId: '' })
    load()
  }

  return (
    <div>
      {msg && <div className="alert alert-success">{msg}</div>}
      <div className="tabs">
        <button className={`tab-btn ${tab === 'properties' ? 'active' : ''}`} onClick={() => setTab('properties')}>Properties ({properties.length})</button>
        <button className={`tab-btn ${tab === 'leads' ? 'active' : ''}`} onClick={() => setTab('leads')}>Customer Leads ({leads.length})</button>
        <button className={`tab-btn ${tab === 'appointments' ? 'active' : ''}`} onClick={() => setTab('appointments')}>Site Visits ({appointments.length})</button>
        <button className={`tab-btn ${tab === 'add' ? 'active' : ''}`} onClick={() => setTab('add')}>+ Add Listing</button>
      </div>

      {tab === 'properties' && (
        <div>
          <div className="toolbar">
            <input className="input" style={{ maxWidth: 220 }} placeholder="Filter location..." value={filters.location} onChange={(e) => setFilters({ ...filters, location: e.target.value })} />
            <select className="select" style={{ maxWidth: 160 }} value={filters.propertyType} onChange={(e) => setFilters({ ...filters, propertyType: e.target.value })}>
              <option value="">All Types</option>
              <option value="1BHK">1BHK</option><option value="2BHK">2BHK</option><option value="3BHK">3BHK</option><option value="VILLA">Villa</option>
            </select>
          </div>
          <div className="grid grid-3">
            {properties.map((p) => (
              <div className="card" key={p.id}>
                <div className="card-header">
                  <span className="badge badge-purple">{p.propertyType}</span>
                  <span className={`badge ${p.availabilityStatus === 'AVAILABLE' ? 'badge-green' : 'badge-amber'}`}>{p.availabilityStatus} ({p.unitsAvailable} units)</span>
                </div>
                <h3 className="card-title" style={{ marginBottom: 4 }}>{p.title}</h3>
                <div style={{ fontSize: '0.82rem', color: '#64748b', marginBottom: 8 }}>{p.location}, {p.city} · {p.areaSqft} sq.ft</div>
                <div style={{ fontSize: '1.25rem', fontWeight: 800, color: '#2563eb', marginBottom: 8 }}>₹{p.priceDisplay}</div>
                <div style={{ fontSize: '0.78rem', color: '#475569', marginBottom: 4 }}>{p.amenities}</div>
                <div style={{ fontSize: '0.74rem', color: '#64748b' }}>RERA: {p.reraId || 'N/A'} · Possession: {p.possessionDate}</div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'leads' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Name</th><th>Phone</th><th>Location</th><th>Type</th><th>Max Budget</th><th>Visit Date</th><th>Status</th><th>Requirements</th></tr></thead>
              <tbody>
                {leads.map((l) => (
                  <tr key={l.id}>
                    <td><strong>{l.customerName}</strong></td>
                    <td>{l.phoneNumber}</td>
                    <td>{l.preferredLocation}</td>
                    <td>{l.propertyType}</td>
                    <td>{l.budgetMaxInr ? `₹${(l.budgetMaxInr / 100000).toFixed(1)}L` : '-'}</td>
                    <td>{l.preferredSiteVisitDate || '-'}</td>
                    <td><span className="badge badge-blue">{l.leadStatus}</span></td>
                    <td style={{ maxWidth: 220, fontSize: '0.78rem' }}>{l.requirements}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'appointments' && (
        <div className="card">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Customer</th><th>Phone</th><th>Date</th><th>Time</th><th>Location</th><th>Status</th><th>Notes</th></tr></thead>
              <tbody>
                {appointments.map((a) => (
                  <tr key={a.id}>
                    <td><strong>{a.customerName}</strong></td>
                    <td>{a.phoneNumber}</td>
                    <td>{a.appointmentDate}</td>
                    <td>{a.appointmentTime}</td>
                    <td>{a.location}</td>
                    <td><span className="badge badge-green">{a.status}</span></td>
                    <td style={{ fontSize: '0.78rem' }}>{a.notes}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'add' && (
        <div className="card">
          <h3 className="card-title" style={{ marginBottom: 14 }}>Add Property Listing</h3>
          <form onSubmit={addProperty}>
            <div className="grid grid-3">
              <div className="form-group"><label>Title</label><input className="input" value={propForm.title} onChange={(e) => setPropForm({ ...propForm, title: e.target.value })} required /></div>
              <div className="form-group">
                <label>Property Type</label>
                <select className="select" value={propForm.propertyType} onChange={(e) => setPropForm({ ...propForm, propertyType: e.target.value })}>
                  <option value="1BHK">1BHK</option><option value="2BHK">2BHK</option><option value="3BHK">3BHK</option><option value="VILLA">VILLA</option>
                </select>
              </div>
              <div className="form-group"><label>Location</label><input className="input" value={propForm.location} onChange={(e) => setPropForm({ ...propForm, location: e.target.value })} required /></div>
              <div className="form-group"><label>Bedrooms</label><input className="input" type="number" value={propForm.bedrooms} onChange={(e) => setPropForm({ ...propForm, bedrooms: e.target.value })} required /></div>
              <div className="form-group"><label>Area (sq.ft)</label><input className="input" type="number" value={propForm.areaSqft} onChange={(e) => setPropForm({ ...propForm, areaSqft: e.target.value })} required /></div>
              <div className="form-group"><label>Price (INR)</label><input className="input" type="number" value={propForm.priceInr} onChange={(e) => setPropForm({ ...propForm, priceInr: e.target.value })} required /></div>
              <div className="form-group"><label>Units Available</label><input className="input" type="number" value={propForm.unitsAvailable} onChange={(e) => setPropForm({ ...propForm, unitsAvailable: e.target.value })} /></div>
              <div className="form-group"><label>RERA ID</label><input className="input" value={propForm.reraId} onChange={(e) => setPropForm({ ...propForm, reraId: e.target.value })} /></div>
              <div className="form-group"><label>Possession</label><input className="input" value={propForm.possessionDate} onChange={(e) => setPropForm({ ...propForm, possessionDate: e.target.value })} /></div>
            </div>
            <div className="form-group"><label>Amenities</label><input className="input" value={propForm.amenities} onChange={(e) => setPropForm({ ...propForm, amenities: e.target.value })} /></div>
            <button className="btn btn-primary" type="submit">Create Property</button>
          </form>
        </div>
      )}
    </div>
  )
}

