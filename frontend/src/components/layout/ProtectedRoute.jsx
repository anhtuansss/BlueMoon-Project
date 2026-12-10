import React from 'react';
import { Link, Navigate } from 'react-router-dom';
import { authService } from '../../services/authService';

/**
 * Thành phần bảo vệ route theo phiên đăng nhập và vai trò người dùng (Thành viên 1 - Nguyên - F01).
 * @param {object} props
 * @param {React.ReactNode} props.children
 * @param {string[]} [props.allowedRoles] - Danh sách vai trò được phép (BQT, NV, RESIDENT). Nếu không truyền thì chỉ cần đăng nhập.
 */
export function ProtectedRoute({ children, allowedRoles }) {
  const isAuth = authService.isAuthenticated();

  if (!isAuth) {
    return <Navigate to="/login" replace />;
  }

  if (allowedRoles && allowedRoles.length > 0) {
    const currentRole = authService.getUserRole();
    if (!currentRole || !allowedRoles.includes(currentRole)) {
      const homeRoute = authService.getHomeRoute(currentRole);
      return (
        <div className="flex flex-col items-center justify-center min-h-[60vh] text-center p-6">
          <h2 className="mb-2 text-2xl font-bold text-bad">Bạn không có quyền truy cập</h2>
          <p className="mb-4 text-mute">
            Tài khoản của bạn ({currentRole || 'Khách'}) không có quyền truy cập chức năng này.
          </p>
          <Link to={homeRoute} className="rounded-ui bg-primary px-4 py-2 text-sm font-semibold text-white transition hover:bg-[#1f3bb3]">
            Về trang chính
          </Link>
        </div>
      );
    }
  }

  return children;
}

export default ProtectedRoute;
