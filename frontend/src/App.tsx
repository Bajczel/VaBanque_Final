import type { ReactNode } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthProvider';
import RequireAuth from './auth/RequireAuth';
import BoardEditorPage from './pages/BoardEditorPage';
import BoardsPage from './pages/BoardsPage';
import CategoriesPage from './pages/CategoriesPage';
import CategoryEditorPage from './pages/CategoryEditorPage';
import HomePage from './pages/HomePage';
import HostPage from './pages/HostPage';
import LoginPage from './pages/LoginPage';
import PlayerPage from './pages/PlayerPage';
import { GameSocketProvider } from './realtime/GameSocketProvider';

/** Host-only page (boards, categories): requires a login. */
const host = (page: ReactNode) => <RequireAuth>{page}</RequireAuth>;

export default function App() {
  return (
    <GameSocketProvider>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/boards" element={host(<BoardsPage />)} />
            <Route path="/boards/new" element={host(<BoardEditorPage />)} />
            <Route path="/boards/:id" element={host(<BoardEditorPage />)} />
            <Route path="/categories" element={host(<CategoriesPage />)} />
            <Route path="/categories/new" element={host(<CategoryEditorPage />)} />
            <Route path="/categories/:id" element={host(<CategoryEditorPage />)} />
            {/* The host screen is authorised by the room's hostKey (saved when the game was created). */}
            <Route path="/host/:roomId" element={<HostPage />} />
            <Route path="/play/:roomId" element={<PlayerPage />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </GameSocketProvider>
  );
}
