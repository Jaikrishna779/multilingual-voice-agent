import React from 'react'
import { Routes, Route, Navigate } from 'react-router-dom'
import MainLayout from './layouts/MainLayout'
import DashboardOverview from './pages/Dashboard/DashboardOverview'
import AgentsPage from './pages/Agents/AgentsPage'
import LiveCallsPage from './pages/Calls/LiveCallsPage'
import CallHistoryPage from './pages/Calls/CallHistoryPage'
import OutgoingCallPage from './pages/Calls/OutgoingCallPage'
import CallSimulatorPage from './pages/Calls/CallSimulatorPage'
import CustomersPage from './pages/Customers/CustomersPage'
import BankingPage from './pages/Banking/BankingPage'
import RealEstatePage from './pages/RealEstate/RealEstatePage'
import SettingsPage from './pages/Settings/SettingsPage'

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<MainLayout />}>
        <Route index element={<DashboardOverview />} />
        <Route path="agents" element={<AgentsPage />} />
        <Route path="simulator" element={<CallSimulatorPage />} />
        <Route path="calls/live" element={<LiveCallsPage />} />
        <Route path="calls/history" element={<CallHistoryPage />} />
        <Route path="calls/outgoing" element={<OutgoingCallPage />} />
        <Route path="customers" element={<CustomersPage />} />
        <Route path="banking" element={<BankingPage />} />
        <Route path="real-estate" element={<RealEstatePage />} />
        <Route path="settings" element={<SettingsPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
