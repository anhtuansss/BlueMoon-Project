import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  // Backend chỉ cho phép CORS từ địa chỉ khai báo (mặc định localhost:5173), nên không tự nhảy sang cổng khác
  server: { port: 5173, strictPort: true },
})
