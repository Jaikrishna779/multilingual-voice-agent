import React, { useEffect, useState } from 'react'
import api from '../../services/api'

export default function CustomersPage() {
  const [customers, setCustomers] = useState([])
  const [filterBiz, setFilterBiz] = useState('')
  const [search, setSearch] = useState('')
  const [form, setForm] = useState({ fullName: '', phoneNumber: '', email: '', businessCategory: 'REAL_ESTATE', preferredLanguage: 'en-IN', requirements: '' })
  const [msg, setMsg] = useState('')

  const load = () => {
    const params = filterBiz ? { businessCategory: filterBiz } : {}
    api.get('/customers', { params }).then((r) => setCustomers(r.data))
  }

  useEffect(() => { load() }, [filterBiz])

  const submit = async (e) => {
    e.preventDefault()
    await api.post('/customers', form)
    setMsg('Customer saved.')
    setForm({ fullName: '', phoneNumber: '', email: '', businessCategory: 'REAL_ESTATE', preferredLanguage: 'en-IN', requirements: '' })
    load()
  }

  const filtered = customers.filter((c) =>
    !search || c.fullName.toLowerCase().includes(search.toLowerCase()) || c.phoneNumber.includes(search)
  )

  return (
    <div>
      {msg && <div className="alert alert-success">{msg}</div>}
      <div className="card" style={{ marginBottom: 18 }}>
        <div className="card-header"><h3 className="card-title">Add Customer</h3></div>
        <form onSubmit={submit}>
          <div className="grid grid-3">
            <div className="form-group"><label>Full Name</label><input className="input" value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} required /></div>
            <div className="form-group"><label>Phone</label><input className="input" value={form.phoneNumber} onChange={(e) => setForm({ ...form, phoneNumber: e.target.value })} required /></div>
            <div className="form-group"><label>Email</label><input className="input" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></div>
            <div className="form-group">
              <label>Category</label>
              <select className="select" value={form.businessCategory} onChange={(e) => setForm({ ...form, businessCategory: e.target.value })}>
                <option value="REAL_ESTATE">Real Estate</option>
                <option value="BANKING">Banking</option>
              </select>
            </div>
            <div className="form-group">
              <label>Language</label>
              <select className="select" value={form.preferredLanguage} onChange={(e) => setForm({ ...form, preferredLanguage: e.target.value })}>
                <option value="en-IN">English</option>
                <option value="te-IN">Telugu</option>
                <option value="hi-IN">Hindi</option>
              </select>
            </div>
            <div className="form-group"><label>Requirements</label><input className="input" value={form.requirements} onChange={(e) => setForm({ ...form, requirements: e.target.value })} /></div>
          </div>
          <button className="btn btn-primary btn-sm" type="submit">Save Customer</button>
        </form>
      </div>

      <div className="card">
        <div className="toolbar">
          <input className="input" style={{ maxWidth: 240 }} placeholder="Search name or phone..." value={search} onChange={(e) => setSearch(e.target.value)} />
          <select className="select" style={{ maxWidth: 180 }} value={filterBiz} onChange={(e) => setFilterBiz(e.target.value)}>
            <option value="">All Categories</option>
            <option value="BANKING">Banking</option>
            <option value="REAL_ESTATE">Real Estate</option>
          </select>
        </div>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Name</th><th>Phone</th><th>Category</th><th>Language</th><th>Requirements</th><th>Lead Status</th><th>Registered</th></tr></thead>
            <tbody>
              {filtered.map((c) => (
                <tr key={c.id}>
                  <td><strong>{c.fullName}</strong></td>
                  <td>{c.phoneNumber}</td>
                  <td><span className={`badge ${c.businessCategory === 'BANKING' ? 'badge-blue' : 'badge-purple'}`}>{c.businessCategory}</span></td>
                  <td>{c.preferredLanguage}</td>
                  <td style={{ maxWidth: 260, fontSize: '0.8rem' }}>{c.requirements || '-'}</td>
                  <td><span className="badge badge-amber">{c.leadStatus}</span></td>
                  <td style={{ fontSize: '0.78rem' }}>{c.createdAt ? new Date(c.createdAt).toLocaleDateString() : '-'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}

