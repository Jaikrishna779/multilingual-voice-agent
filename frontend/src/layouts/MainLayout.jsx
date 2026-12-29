import React from 'react'
import { NavLink, Outlet, useLocation } from 'react-router-dom'
import {
  LayoutDashboard, Bot, PhoneCall, History, PhoneOutgoing, Users,
  Landmark, Building2, Settings, Mic
} from 'lucide-react'
import { useAuth } from '../context/AuthContext'

const TITLES = {
  '/': 'Dashboard Overview',
  '/agents': 'AI Agents Configuration',
  '/simulator': 'Local Voice Call Simulator',
  '/calls/live': 'Live Calls Monitor',
  '/calls/history': 'Call History',
  '/calls/outgoing': 'Outgoing Calls & Consent',
  '/customers': 'Customers & Leads',
  '/banking': 'Banking Module (Mock Demo)',
  '/real-estate': 'Real Estate Module',
  '/settings': 'Platform Settings',
}

export default function MainLayout() {
  const { user } = useAuth()
  const location = useLocation()
  const title = TITLES[location.pathname] || 'VoiceFlow AI'

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-icon">VF</div>
          <div>
            <h1>VoiceFlow AI</h1>
            <span>TE · EN · HI Local Dev</span>
          </div>
        </div>

        <nav className="nav-section">
          <div className="nav-label">Core</div>
          <NavLink to="/" end className="nav-link"><LayoutDashboard size={17} /> Overview</NavLink>
          <NavLink to="/simulator" className="nav-link"><Mic size={17} /> Call Simulator</NavLink>
          <NavLink to="/agents" className="nav-link"><Bot size={17} /> AI Agents</NavLink>

          <div className="nav-label">Calling</div>
          <NavLink to="/calls/live" className="nav-link"><PhoneCall size={17} /> Live Calls</NavLink>
          <NavLink to="/calls/history" className="nav-link"><History size={17} /> Call History</NavLink>
          <NavLink to="/calls/outgoing" className="nav-link"><PhoneOutgoing size={17} /> Outgoing Calls</NavLink>

          <div className="nav-label">Domains</div>
          <NavLink to="/customers" className="nav-link"><Users size={17} /> Customers</NavLink>
          <NavLink to="/banking" className="nav-link"><Landmark size={17} /> Banking</NavLink>
          <NavLink to="/real-estate" className="nav-link"><Building2 size={17} /> Real Estate</NavLink>

          <div className="nav-label">System</div>
          <NavLink to="/settings" className="nav-link"><Settings size={17} /> Settings</NavLink>
        </nav>

        <div className="sidebar-footer">
          <div style={{ color: '#fff', fontWeight: 600 }}>{user?.fullName}</div>
          <div>Local Dev Mode · No Login</div>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-title">
            <h2>{title}</h2>
          </div>
          <div className="topbar-actions">
            <span className="badge badge-amber">LOCAL DEV · MOCK SAFE</span>
            <span className="badge badge-blue">తెలుగు · EN · हिंदी</span>
          </div>
        </header>
        <main className="page-content">
          <Outlet />
        </main>
      </div>
    </div>
  )
}

