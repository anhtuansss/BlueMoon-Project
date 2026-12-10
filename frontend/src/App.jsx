import { Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from './layouts/AppShell';
import { LoginPage } from './pages/auth/LoginPage';
import { DashboardPage } from './pages/dashboard/DashboardPage';
import { ApartmentsPage } from './pages/apartments/ApartmentsPage';
import { ResidentsPage } from './pages/residents/ResidentsPage';
import { MyResidence } from './pages/residents/MyResidence';
import { ResidencyPage } from './pages/residency/ResidencyPage';
import { FeesPage } from './pages/fees/FeesPage';
import { PaymentsPage } from './pages/payments/PaymentsPage';
import { ReportsPage } from './pages/reports/ReportsPage';
import { NoticesPage } from './pages/notices/NoticesPage';
import { IssuesPage } from './pages/issues/IssuesPage';
import { AccountsPage } from './pages/accounts/AccountsPage';
import { ProtectedRoute } from './components/layout/ProtectedRoute';
import { authService } from './services/authService';

function DefaultRedirect() {
  if (!authService.isAuthenticated()) {
    return <Navigate to="/login" replace />;
  }
  return <Navigate to={authService.getHomeRoute()} replace />;
}

export const App = () => (
  <Routes>
    <Route path="/login" element={<LoginPage />} />
    <Route
      element={
        <ProtectedRoute>
          <AppShell />
        </ProtectedRoute>
      }
    >
      <Route
        path="/dashboard"
        element={
          <ProtectedRoute allowedRoles={['BQT', 'NV']}>
            <DashboardPage />
          </ProtectedRoute>
        }
      />
      <Route
        path="/resident-portal"
        element={
          <ProtectedRoute allowedRoles={['RESIDENT']}>
            <MyResidence />
          </ProtectedRoute>
        }
      />
      <Route path="/apartments" element={<ApartmentsPage />} />
      <Route path="/residents" element={<ResidentsPage />} />
      <Route
        path="/residency"
        element={
          <ProtectedRoute allowedRoles={['BQT', 'NV']}>
            <ResidencyPage />
          </ProtectedRoute>
        }
      />
      <Route path="/fees" element={<FeesPage />} />
      <Route path="/payments" element={<PaymentsPage />} />
      <Route
        path="/reports"
        element={
          <ProtectedRoute allowedRoles={['BQT', 'NV']}>
            <ReportsPage />
          </ProtectedRoute>
        }
      />
      <Route path="/notices" element={<NoticesPage />} />
      <Route path="/issues" element={<IssuesPage />} />
      <Route
        path="/accounts"
        element={
          <ProtectedRoute allowedRoles={['BQT', 'NV']}>
            <AccountsPage />
          </ProtectedRoute>
        }
      />
    </Route>
    <Route path="*" element={<DefaultRedirect />} />
  </Routes>
);

export default App;
