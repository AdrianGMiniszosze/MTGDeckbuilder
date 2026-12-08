import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import {
  bootstrapSession,
  fetchCurrentUser,
  logoutRequest,
  restoreSession,
  signIn as signInRequest,
  type LoginRequest,
  type User,
} from '../api/auth';
import { clearSession, hasSessionHint, subscribeSession } from '../api/tokenStore';

export type SessionStatus = 'loading' | 'anonymous' | 'authenticated';

interface SessionState {
  status: SessionStatus;
  user: User | null;
}

interface SessionContextValue extends SessionState {
  signIn: (credentials: LoginRequest) => Promise<User>;
  signOut: () => Promise<void>;
  /**
   * Drops the session locally without calling the API. Used when the server has
   * already revoked the refresh cookie (password change, email confirmation).
   */
  endLocalSession: () => void;
  /** Reloads the profile from the API and stores it (used after a profile update). */
  refreshUser: () => Promise<User>;
  /** Replaces the cached profile with a server response. */
  setUser: (user: User) => void;
}

const SessionContext = createContext<SessionContextValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<SessionState>({ status: 'loading', user: null });

  useEffect(() => {
    let active = true;

    void bootstrapSession().then((user) => {
      if (!active) return;
      // A logout may have happened while the bootstrap was in flight.
      setState(
        user && hasSessionHint()
          ? { status: 'authenticated', user }
          : { status: 'anonymous', user: null },
      );
    });

    const unsubscribe = subscribeSession((change) => {
      if (!change.hasSessionHint) {
        setState({ status: 'anonymous', user: null });
        return;
      }
      // Login in another tab: this tab has no access token, so restore it.
      if (change.source === 'storage') {
        void restoreSession().then((user) => {
          if (active && user && hasSessionHint()) {
            setState({ status: 'authenticated', user });
          }
        });
      }
    });

    return () => {
      active = false;
      unsubscribe();
    };
  }, []);

  const signIn = useCallback(async (credentials: LoginRequest) => {
    const user = await signInRequest(credentials);
    setState({ status: 'authenticated', user });
    return user;
  }, []);

  const signOut = useCallback(async () => {
    try {
      // The API clears the HttpOnly cookie; JavaScript cannot remove it.
      await logoutRequest();
    } catch {
      // Offline or rate-limited: the cookie may survive, but the local UI logs out.
    }
    clearSession();
    setState({ status: 'anonymous', user: null });
  }, []);

  const endLocalSession = useCallback(() => {
    clearSession();
    setState({ status: 'anonymous', user: null });
  }, []);

  const refreshUser = useCallback(async () => {
    const user = await fetchCurrentUser();
    setState({ status: 'authenticated', user });
    return user;
  }, []);

  const setUser = useCallback((user: User) => {
    setState({ status: 'authenticated', user });
  }, []);

  const value = useMemo<SessionContextValue>(
    () => ({ ...state, signIn, signOut, endLocalSession, refreshUser, setUser }),
    [state, signIn, signOut, endLocalSession, refreshUser, setUser],
  );

  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionContextValue {
  const context = useContext(SessionContext);
  if (!context) {
    throw new Error('useSession must be used inside <SessionProvider>');
  }
  return context;
}
