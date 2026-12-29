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
  const [compForm, setCompForm] = useState({ category: 'CARD_SERVICE', description: '', priority: 'MEDIUM' })
  const [msg, setMsg] = useState('')

  const load = () => {
    api.get('/banking/loans').then((r) => setLoans(r.data))
    api.get('/banking/complaints').then((r) => setComplaints(r.data))
    api.get('/banking/profile').then((r) => setProfile(r.data))
    if (isAdmin) {
      api.get('/banking/accounts/mock').then((r) => setAccounts(r.data)).catch(() => {})
      api.get('/banking/transactions/mock').then((r) => setTxns(r.data)).catch(() => {})
    }
  }

  useEffect(() => { load() }, [isAdmin])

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

      <div className="tabs">
        <button className={`tab-btn ${tab === 'loans' ? 'active' : ''}`} onClick={() => setTab('loans')}>Loan Products</button>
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

