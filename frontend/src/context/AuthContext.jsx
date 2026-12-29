import React, { createContext, useContext } from 'react'

const LOCAL_DEV_USER = {
  username: 'admin',
  fullName: 'Local Administrator',
  email: 'admin@voiceagent.local',
  role: 'ROLE_ADMIN',
  tenantId: 1,
  tenantName: 'ABC Multi-Domain Voice Platform',
}

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  return (
    <AuthContext.Provider value={{ user: LOCAL_DEV_USER, isAuthenticated: true }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  return useContext(AuthContext)
}
