import { lazy } from 'react';
import { Route, Routes } from 'react-router';
import { AppShell } from './components/AppShell';
import { LandingPage } from './pages/LandingPage';

const ExplorePage = lazy(() =>
  import('./pages/ExplorePage').then(({ ExplorePage }) => ({ default: ExplorePage })),
);
const DecksPage = lazy(() =>
  import('./pages/DecksPage').then(({ DecksPage }) => ({ default: DecksPage })),
);
const DeckPage = lazy(() =>
  import('./pages/DeckPage').then(({ DeckPage }) => ({ default: DeckPage })),
);
const SharedDeckPage = lazy(() =>
  import('./pages/SharedDeckPage').then(({ SharedDeckPage }) => ({
    default: SharedDeckPage,
  })),
);
const ReviewsPage = lazy(() =>
  import('./pages/ReviewsPage').then(({ ReviewsPage }) => ({ default: ReviewsPage })),
);
const CardTagsPage = lazy(() =>
  import('./pages/CardTagsPage').then(({ CardTagsPage }) => ({ default: CardTagsPage })),
);
const AccountPage = lazy(() =>
  import('./pages/AccountPage').then(({ AccountPage }) => ({ default: AccountPage })),
);
const CardPage = lazy(() =>
  import('./pages/CardPage').then(({ CardPage }) => ({ default: CardPage })),
);
const CollectionPage = lazy(() =>
  import('./pages/CollectionPage').then(({ CollectionPage }) => ({ default: CollectionPage })),
);
const LoginPage = lazy(() =>
  import('./pages/LoginPage').then(({ LoginPage }) => ({ default: LoginPage })),
);
const RegisterPage = lazy(() =>
  import('./pages/RegisterPage').then(({ RegisterPage }) => ({ default: RegisterPage })),
);
const VerifyEmailPage = lazy(() =>
  import('./pages/VerifyEmailPage').then(({ VerifyEmailPage }) => ({ default: VerifyEmailPage })),
);
const ConfirmEmailPage = lazy(() =>
  import('./pages/ConfirmEmailPage').then(({ ConfirmEmailPage }) => ({ default: ConfirmEmailPage })),
);
const ResetPasswordPage = lazy(() =>
  import('./pages/ResetPasswordPage').then(({ ResetPasswordPage }) => ({ default: ResetPasswordPage })),
);
const DesignSystemPage = lazy(() =>
  import('./pages/DesignSystemPage').then(({ DesignSystemPage }) => ({ default: DesignSystemPage })),
);
const NotFoundPage = lazy(() =>
  import('./pages/NotFoundPage').then(({ NotFoundPage }) => ({ default: NotFoundPage })),
);

export default function App() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<LandingPage />} />
        <Route path="explore" element={<ExplorePage />} />
        <Route path="decks" element={<DecksPage />} />
        <Route path="decks/:id" element={<DeckPage />} />
        <Route path="shared/decks/:token" element={<SharedDeckPage />} />
        <Route path="collection" element={<CollectionPage />} />
        <Route path="reviews" element={<ReviewsPage />} />
        <Route path="card-tags" element={<CardTagsPage />} />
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
