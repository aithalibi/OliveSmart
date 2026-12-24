import { Navigate, Route, Routes } from 'react-router-dom'
import { AppShell } from './components/AppShell'
import { ErrorBoundary } from './components/ErrorBoundary'
import { ProtectedRoute } from './components/ProtectedRoute'
import { LoginPage } from './pages/LoginPage'
import { DashboardPage } from './pages/DashboardPage'
import { ExploitantSpace } from './spaces/ExploitantSpace'
import { AgronomeSpace } from './spaces/AgronomeSpace'
import { PlanificateurSpace } from './spaces/PlanificateurSpace'
import { AdminSpace } from './spaces/AdminSpace'
import { MlSpace } from './spaces/MlSpace'

export function App() {
  return (
    <ErrorBoundary>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route
          element={
            <ProtectedRoute>
              <AppShell />
            </ProtectedRoute>
          }
        >
          <Route index element={<DashboardPage />} />
          <Route
            path="exploitant"
            element={
              <ProtectedRoute roles={['EXPLOITANT', 'ADMIN']}>
                <ExploitantSpace />
              </ProtectedRoute>
            }
          />
          <Route
            path="agronome"
            element={
              <ProtectedRoute roles={['AGRONOME', 'ADMIN']}>
                <AgronomeSpace />
              </ProtectedRoute>
            }
          />
          <Route
            path="planificateur"
            element={
              <ProtectedRoute roles={['PLANIFICATEUR', 'ADMIN']}>
                <PlanificateurSpace />
              </ProtectedRoute>
            }
          />
          <Route
            path="admin"
            element={
              <ProtectedRoute roles={['ADMIN']}>
                <AdminSpace />
              </ProtectedRoute>
            }
          />
          <Route
            path="ml"
            element={
              <ProtectedRoute roles={['ML_ENGINEER', 'ADMIN']}>
                <MlSpace />
              </ProtectedRoute>
            }
          />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Route>
      </Routes>
    </ErrorBoundary>
  )
}
