import { Route, Routes } from 'react-router';
import { AppShell } from './components/AppShell';
import { AccountPage } from './pages/AccountPage';
import { CardPage } from './pages/CardPage';
import { ConfirmEmailPage } from './pages/ConfirmEmailPage';
import { DesignSystemPage } from './pages/DesignSystemPage';
import { LandingPage } from './pages/LandingPage';
import { LoginPage } from './pages/LoginPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { PlaceholderPage } from './pages/PlaceholderPage';
import { RegisterPage } from './pages/RegisterPage';
import { ResetPasswordPage } from './pages/ResetPasswordPage';
import { VerifyEmailPage } from './pages/VerifyEmailPage';

export default function App() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<LandingPage />} />
        <Route
          path="explore"
          element={
            <PlaceholderPage
              titleKey="pages.explore.title"
              descriptionKey="pages.explore.description"
              phase="15.3"
            />
          }
        />
        <Route
          path="decks"
          element={
            <PlaceholderPage
              titleKey="pages.decks.title"
              descriptionKey="pages.decks.description"
              phase="16"
            />
          }
        />
        <Route path="account" element={<AccountPage />} />
        <Route path="cards/:id" element={<CardPage />} />
        <Route path="login" element={<LoginPage />} />
        <Route path="register" element={<RegisterPage />} />
        <Route path="verify-email" element={<VerifyEmailPage />} />
        <Route path="confirm-email" element={<ConfirmEmailPage />} />
        <Route path="reset-password" element={<ResetPasswordPage />} />
        {import.meta.env.DEV ? <Route path="_design" element={<DesignSystemPage />} /> : null}
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
