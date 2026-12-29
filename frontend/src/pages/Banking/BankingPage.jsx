import React, { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import api from '../../services/api'

export default function BankingPage() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ROLE_ADMIN'
  const [tab, setTab] = useState('loans')
  const [loans, setLoans] = useState([])
  const [accounts, setAccounts] = useState([])
  const [txns, setTxns] = useState([])
  const [complaints, setComplaints] = useState([])
  const [profile, setProfile] = useState(null)
  const [knowledge, setKnowledge] = useState([])
  const [kbCategory, setKbCategory] = useState('ALL')
  const [kbSearch, setKbSearch] = useState('')
  const [editingKbId, setEditingKbId] = useState(null)
  const [kbForm, setKbForm] = useState({
    category: 'ACCOUNTS', topicKey: '', title: '', keywords: '',
    contentEn: '', contentTe: '', contentHi: '',
    sourceLabel: 'BANK_POLICY_CONFIG', requiresAuth: false, requiresBranchConfirmation: false, enabled: true,
  })
  const [compForm, setCompForm] = useState({ category: 'CARD_SERVICE', description: '', priority: 'MEDIUM' })
  const [msg, setMsg] = useState('')
  const [err, setErr] = useState('')

  const KB_CATEGORIES = ['ALL', 'ACCOUNTS', 'CARDS', 'DIGITAL_BANKING', 'LOANS', 'CREDIT_SCORE', 'DEPOSITS', 'TRANSACTIONS', 'BANK_SERVICES', 'SECURITY']

  const loadKnowledge = (cat = kbCategory, q = kbSearch) => {
    const params = new URLSearchParams()
    if (cat && cat !== 'ALL') params.set('category', cat)
    if (q && q.trim()) params.set('q', q.trim())
    const suffix = params.toString() ? `?${params.toString()}` : ''
    api.get(`/banking/knowledge${suffix}`).then((r) => setKnowledge(r.data)).catch(() => {})
  }

  const load = () => {
    api.get('/banking/loans').then((r) => setLoans(r.data))
    api.get('/banking/complaints').then((r) => setComplaints(r.data))
    api.get('/banking/profile').then((r) => setProfile(r.data))
    loadKnowledge()
    if (isAdmin) {
      api.get('/banking/accounts/mock').then((r) => setAccounts(r.data)).catch(() => {})
      api.get('/banking/transactions/mock').then((r) => setTxns(r.data)).catch(() => {})
    }
  }

  useEffect(() => { load() }, [isAdmin])

  const resetKbForm = () => {
    setEditingKbId(null)
    setKbForm({
      category: 'ACCOUNTS', topicKey: '', title: '', keywords: '',
      contentEn: '', contentTe: '', contentHi: '',
      sourceLabel: 'BANK_POLICY_CONFIG', requiresAuth: false, requiresBranchConfirmation: false, enabled: true,
    })
  }

  const saveKnowledge = async (e) => {
    e.preventDefault()
    setErr('')
    try {
      if (editingKbId) {
        await api.put(`/banking/knowledge/${editingKbId}`, kbForm)
        setMsg(`Updated knowledge entry: ${kbForm.topicKey}`)
      } else {
        const { data } = await api.post('/banking/knowledge', kbForm)
        setMsg(`Added knowledge entry: ${data.topicKey}`)
      }
      resetKbForm()
      loadKnowledge()
    } catch (error) {
      setErr(error.response?.data?.message || 'Failed to save knowledge entry')
    }
  }

  const editKnowledge = (item) => {
    setEditingKbId(item.id)
    setKbForm({
      category: item.category || 'ACCOUNTS',
      topicKey: item.topicKey || '',
      title: item.title || '',
      keywords: item.keywords || '',
      contentEn: item.contentEn || '',
      contentTe: item.contentTe || '',
      contentHi: item.contentHi || '',
      sourceLabel: item.sourceLabel || 'BANK_POLICY_CONFIG',
      requiresAuth: Boolean(item.requiresAuth),
      requiresBranchConfirmation: Boolean(item.requiresBranchConfirmation),
      enabled: item.enabled !== false,
    })
  }

  const toggleKnowledge = async (item) => {
    setErr('')
    try {
      await api.put(`/banking/knowledge/${item.id}`, { ...item, enabled: !item.enabled })
      setMsg(`${item.topicKey} ${!item.enabled ? 'enabled' : 'disabled'}`)
      loadKnowledge()
    } catch (error) {
      setErr(error.response?.data?.message || 'Failed to update knowledge entry')
    }
  }

  const deleteKnowledge = async (item) => {
    setErr('')
    try {
      await api.delete(`/banking/knowledge/${item.id}`)
      setMsg(`Deleted knowledge entry: ${item.topicKey}`)
      if (editingKbId === item.id) resetKbForm()
      loadKnowledge()
    } catch (error) {
      setErr(error.response?.data?.message || 'Failed to delete knowledge entry')
    }
  }

  const submitComplaint = async (e) => {
    e.preventDefault()
    const { data } = await api.post('/banking/complaints', { ...compForm, businessType: 'BANKING' })
    setMsg(`Complaint ticket registered: ${data.ticketNumber}`)
    setCompForm({ category: 'CARD_SERVICE', description: '', priority: 'MEDIUM' })
    load()
  }

  const faqs = (() => { try { return JSON.parse(profile?.faqsJson || '[]') } catch { return [] } })()
  const branches = (() => { try { return JSON.parse(profile?.branchInfoJson || '[]') } catch { return [] } })()

  return (
    <div>
      <div className="alert alert-info">
        <strong>SECURITY NOTICE:</strong> All banking balances and transactions are strictly <strong>DEMO MOCK DATA</strong>. Sensitive mock records are restricted to <code>ROLE_ADMIN</code>. The AI agent never asks for OTP, ATM PIN, CVV, passwords, or full card numbers.
      </div>
      {msg && <div className="alert alert-success">{msg}</div>}
      {err && <div className="alert alert-danger">{err}</div>}

      <div className="tabs">
        <button className={`tab-btn ${tab === 'loans' ? 'active' : ''}`} onClick={() => setTab('loans')}>Loan Products</button>
        <button className={`tab-btn ${tab === 'knowledge' ? 'active' : ''}`} onClick={() => setTab('knowledge')}>Knowledge Base ({knowledge.length})</button>
        <button className={`tab-btn ${tab === 'faqs' ? 'active' : ''}`} onClick={() => setTab('faqs')}>FAQs & Branches</button>
        <button className={`tab-btn ${tab === 'complaints' ? 'active' : ''}`} onClick={() => setTab('complaints')}>Complaints</button>
        <button className={`tab-btn ${tab === 'accounts' ? 'active' : ''}`} onClick={() => setTab('accounts')}>Mock Accounts (Admin)</button>
      </div>

      {tab === 'loans' && (
        <div className="grid grid-2">
          {loans.map((l) => (
            <div className="card" key={l.id}>
              <div className="card-header">
                <h3 className="card-title">{l.loanName}</h3>
                <span className="badge badge-blue">{l.loanType}</span>
              </div>
              <p style={{ fontSize: '1.1rem', fontWeight: 700, color: '#2563eb', marginBottom: 6 }}>
                {l.interestRateMin}% – {l.interestRateMax}% p.a.
              </p>
              <p style={{ fontSize: '0.84rem', color: '#475569', marginBottom: 6 }}><strong>Eligibility:</strong> {l.eligibilityCriteria}</p>
              <p style={{ fontSize: '0.8rem', color: '#64748b' }}>Max Tenure: {l.maxTenureYears} years · Fee: {l.processingFeeInfo}</p>
            </div>
          ))}
        </div>
      )}

      {tab === 'knowledge' && (
        <div>
          <div className="card" style={{ marginBottom: 16 }}>
            <div className="card-header" style={{ flexWrap: 'wrap', gap: 10 }}>
              <h3 className="card-title">Open-Ended Banking Knowledge Base</h3>
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <select
                  className="select"
                  style={{ width: 180 }}
                  value={kbCategory}
                  onChange={(e) => { setKbCategory(e.target.value); loadKnowledge(e.target.value, kbSearch) }}
                >
                  {KB_CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
                </select>
                <input
                  className="input"
                  style={{ width: 220 }}
                  placeholder="Search EN / TE / HI topics..."
                  value={kbSearch}
                  onChange={(e) => { setKbSearch(e.target.value); loadKnowledge(kbCategory, e.target.value) }}
                />
              </div>
            </div>
            <p style={{ fontSize: '0.82rem', color: '#64748b', marginBottom: 12 }}>
              Admins can add, edit, or toggle banking policies here without modifying Java source code. Sarvam LLM retrieves matching entries on every banking turn and marks branch-confirmation items honestly.
            </p>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr><th>Category</th><th>Topic</th><th>Source</th><th>Flags</th><th>Status</th>{isAdmin && <th>Actions</th>}</tr>
                </thead>
                <tbody>
                  {knowledge.map((item) => (
                    <tr key={item.id}>
                      <td><span className="badge badge-blue">{item.category}</span></td>
                      <td>
                        <div style={{ fontWeight: 600, fontSize: '0.86rem' }}>{item.title}</div>
                        <code style={{ fontSize: '0.72rem' }}>{item.topicKey}</code>
                        <div style={{ fontSize: '0.78rem', color: '#475569', marginTop: 4 }}>{item.contentEn}</div>
                      </td>
                      <td><span className="badge badge-purple">{item.sourceLabel}</span></td>
                      <td style={{ fontSize: '0.74rem' }}>
                        {item.requiresAuth && <div>Auth Required</div>}
                        {item.requiresBranchConfirmation && <div style={{ color: '#b45309' }}>Confirm at Branch</div>}
                        {!item.requiresAuth && !item.requiresBranchConfirmation && <span style={{ color: '#64748b' }}>General</span>}
                      </td>
                      <td>
                        <span className={`badge ${item.enabled ? 'badge-green' : 'badge-red'}`}>
                          {item.enabled ? 'ACTIVE' : 'DISABLED'}
                        </span>
                      </td>
                      {isAdmin && (
                        <td style={{ whiteSpace: 'nowrap' }}>
                          <button className="btn btn-outline btn-sm" style={{ marginRight: 4 }} onClick={() => editKnowledge(item)}>Edit</button>
                          <button className="btn btn-outline btn-sm" style={{ marginRight: 4 }} onClick={() => toggleKnowledge(item)}>
                            {item.enabled ? 'Disable' : 'Enable'}
                          </button>
                          <button className="btn btn-outline btn-sm" style={{ color: '#dc2626' }} onClick={() => deleteKnowledge(item)}>Delete</button>
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {isAdmin && (
            <div className="card">
              <div className="card-header">
                <h3 className="card-title">{editingKbId ? `Edit Entry: ${kbForm.topicKey}` : 'Add Banking Knowledge Entry'}</h3>
                {editingKbId && <button className="btn btn-outline btn-sm" onClick={resetKbForm}>Cancel Edit</button>}
              </div>
              <form onSubmit={saveKnowledge}>
                <div className="grid grid-3" style={{ gap: 12 }}>
                  <div className="form-group">
                    <label>Category</label>
                    <select className="select" value={kbForm.category} onChange={(e) => setKbForm({ ...kbForm, category: e.target.value })}>
                      {KB_CATEGORIES.filter((c) => c !== 'ALL').map((c) => <option key={c} value={c}>{c}</option>)}
                    </select>
                  </div>
                  <div className="form-group">
                    <label>Topic Key (unique)</label>
                    <input className="input" placeholder="e.g. CARD_ANNUAL_FEE" value={kbForm.topicKey} onChange={(e) => setKbForm({ ...kbForm, topicKey: e.target.value })} required />
                  </div>
                  <div className="form-group">
                    <label>Source Label</label>
                    <select className="select" value={kbForm.sourceLabel} onChange={(e) => setKbForm({ ...kbForm, sourceLabel: e.target.value })}>
                      <option value="BANK_POLICY_CONFIG">BANK_POLICY_CONFIG</option>
                      <option value="RBI_GUIDANCE">RBI_GUIDANCE</option>
                      <option value="DATABASE_PRODUCT_INFO">DATABASE_PRODUCT_INFO</option>
                      <option value="STANDARD_BANKING_PROCEDURE">STANDARD_BANKING_PROCEDURE</option>
                    </select>
                  </div>
                </div>
                <div className="grid grid-2" style={{ gap: 12 }}>
                  <div className="form-group">
                    <label>Title</label>
                    <input className="input" value={kbForm.title} onChange={(e) => setKbForm({ ...kbForm, title: e.target.value })} required />
                  </div>
                  <div className="form-group">
                    <label>Multilingual Keywords (comma-separated EN, TE, HI)</label>
                    <input className="input" placeholder="fd, fixed deposit, ఎఫ్‌డి, एफडी" value={kbForm.keywords} onChange={(e) => setKbForm({ ...kbForm, keywords: e.target.value })} />
                  </div>
                </div>
                <div className="form-group">
                  <label>Verified Answer (English)</label>
                  <textarea className="textarea" rows={2} value={kbForm.contentEn} onChange={(e) => setKbForm({ ...kbForm, contentEn: e.target.value })} required />
                </div>
                <div className="grid grid-2" style={{ gap: 12 }}>
                  <div className="form-group">
                    <label>Verified Answer (Telugu — optional)</label>
                    <textarea className="textarea" rows={2} value={kbForm.contentTe} onChange={(e) => setKbForm({ ...kbForm, contentTe: e.target.value })} />
                  </div>
                  <div className="form-group">
                    <label>Verified Answer (Hindi — optional)</label>
                    <textarea className="textarea" rows={2} value={kbForm.contentHi} onChange={(e) => setKbForm({ ...kbForm, contentHi: e.target.value })} />
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 18, marginBottom: 12, flexWrap: 'wrap', fontSize: '0.84rem' }}>
                  <label><input type="checkbox" checked={kbForm.requiresAuth} onChange={(e) => setKbForm({ ...kbForm, requiresAuth: e.target.checked })} /> Requires customer authentication</label>
                  <label><input type="checkbox" checked={kbForm.requiresBranchConfirmation} onChange={(e) => setKbForm({ ...kbForm, requiresBranchConfirmation: e.target.checked })} /> Requires branch confirmation for exact fees/rates</label>
                  <label><input type="checkbox" checked={kbForm.enabled} onChange={(e) => setKbForm({ ...kbForm, enabled: e.target.checked })} /> Enabled</label>
                </div>
                <button className="btn btn-primary btn-sm" type="submit">{editingKbId ? 'Update Entry' : 'Add Knowledge Entry'}</button>
              </form>
            </div>
          )}
        </div>
      )}

      {tab === 'faqs' && (
        <div className="grid grid-2">
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>Banking FAQs</h3>
            {faqs.map((f, i) => (
              <div key={i} style={{ marginBottom: 12, paddingBottom: 10, borderBottom: '1px solid #e2e8f0' }}>
                <div style={{ fontWeight: 600, fontSize: '0.88rem' }}>{f.q}</div>
                <div style={{ fontSize: '0.83rem', color: '#475569', marginTop: 3 }}>{f.a}</div>
              </div>
            ))}
          </div>
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>Branch Directory</h3>
            {branches.map((b, i) => (
              <div key={i} style={{ marginBottom: 12, padding: 10, background: '#f8fafc', borderRadius: 8 }}>
                <div style={{ fontWeight: 700 }}>{b.branch}</div>
                <div style={{ fontSize: '0.82rem', color: '#475569' }}>{b.address}</div>
                <div style={{ fontSize: '0.78rem', color: '#2563eb', marginTop: 3 }}>IFSC: {b.ifsc} · {b.hours}</div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'complaints' && (
        <div className="grid grid-2">
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>Register Complaint</h3>
            <form onSubmit={submitComplaint}>
              <div className="form-group">
                <label>Category</label>
                <select className="select" value={compForm.category} onChange={(e) => setCompForm({ ...compForm, category: e.target.value })}>
                  <option value="CARD_SERVICE">Card Service</option>
                  <option value="UPI_TRANSACTION">UPI / Transaction</option>
                  <option value="ACCOUNT_ACCESS">Account Access</option>
                  <option value="LOAN_QUERY">Loan Query</option>
                </select>
              </div>
              <div className="form-group">
                <label>Priority</label>
                <select className="select" value={compForm.priority} onChange={(e) => setCompForm({ ...compForm, priority: e.target.value })}>
                  <option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option>
                </select>
              </div>
              <div className="form-group">
                <label>Description</label>
                <textarea className="textarea" value={compForm.description} onChange={(e) => setCompForm({ ...compForm, description: e.target.value })} required />
              </div>
              <button className="btn btn-primary btn-sm" type="submit">Register Ticket</button>
            </form>
          </div>
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>Complaint Records</h3>
            <div className="table-wrap">
              <table>
                <thead><tr><th>Ticket</th><th>Category</th><th>Priority</th><th>Status</th><th>Description</th></tr></thead>
                <tbody>
                  {complaints.map((c) => (
                    <tr key={c.id}>
                      <td><code>{c.ticketNumber}</code></td>
                      <td>{c.category}</td>
                      <td><span className="badge badge-amber">{c.priority}</span></td>
                      <td><span className="badge badge-blue">{c.status}</span></td>
                      <td style={{ fontSize: '0.8rem' }}>{c.description}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {tab === 'accounts' && (
        !isAdmin ? (
          <div className="alert alert-danger">Access Denied: Only <code>ROLE_ADMIN</code> users may view mock banking account and transaction records.</div>
        ) : (
          <div>
            <div className="card" style={{ marginBottom: 16 }}>
              <h3 className="card-title" style={{ marginBottom: 10 }}>Mock Bank Accounts (Demo Only)</h3>
              <div className="table-wrap">
                <table>
                  <thead><tr><th>Ref</th><th>Customer</th><th>Phone</th><th>Account</th><th>Type</th><th>Balance (INR)</th><th>Branch / IFSC</th></tr></thead>
                  <tbody>
                    {accounts.map((a) => (
                      <tr key={a.id}>
                        <td><code>{a.accountReferenceId}</code></td>
                        <td>{a.customerName}</td>
                        <td>{a.customerPhone}</td>
                        <td>{a.accountNumberMasked}</td>
                        <td>{a.accountType}</td>
                        <td><strong>₹{Number(a.balanceInr).toLocaleString('en-IN')}</strong></td>
                        <td style={{ fontSize: '0.78rem' }}>{a.branchName} ({a.ifscCode})</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
            <div className="card">
              <h3 className="card-title" style={{ marginBottom: 10 }}>Mock Transactions (Demo Only)</h3>
              <div className="table-wrap">
                <table>
                  <thead><tr><th>Txn Ref</th><th>Account</th><th>Type</th><th>Amount</th><th>Description</th><th>Balance After</th></tr></thead>
                  <tbody>
                    {txns.map((t) => (
                      <tr key={t.id}>
                        <td><code>{t.txnRef}</code></td>
                        <td>{t.accountNumberMasked}</td>
                        <td><span className={`badge ${t.txnType === 'CREDIT' ? 'badge-green' : 'badge-red'}`}>{t.txnType}</span></td>
                        <td>₹{Number(t.amountInr).toLocaleString('en-IN')}</td>
                        <td>{t.description}</td>
                        <td>₹{Number(t.balanceAfterInr).toLocaleString('en-IN')}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        )
      )}
    </div>
  )
}

