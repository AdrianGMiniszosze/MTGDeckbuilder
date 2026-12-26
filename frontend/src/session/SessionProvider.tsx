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
  logoutRequest,
  restoreSession,
  signIn as signInRequest,
  type LoginRequest,
  type User,
} from '../api/auth';
import { clearSession, hasSessionHint, subscribeSession } from '../api/tokenStore';

export type SessionStatus = 'loading' | 'anonymous' | 'authenticated';
export type LogoutStatus = 'idle' | 'pending' | 'failed';

interface SessionState {
  status: SessionStatus;
  user: User | null;
  logoutStatus: LogoutStatus;
}

interface SessionContextValue extends SessionState {
  signIn: (credentials: LoginRequest) => Promise<User>;
  /** Resolves true only after the server confirms logout and the local session clears. */
  signOut: () => Promise<boolean>;
  /**
   * Drops the session locally without calling the API. Used when the server has
   * already revoked the refresh cookie (password change, email confirmation).
   */
  endLocalSession: () => void;
  /** Replaces the cached profile with a server response. */
  setUser: (user: User) => void;
}

const SessionContext = createContext<SessionContextValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<SessionState>({
    status: 'loading',
    user: null,
    logoutStatus: 'idle',
  });

  useEffect(() => {
    let active = true;

    void bootstrapSession().then((user) => {
      if (!active) return;
      // A logout may have happened while the bootstrap was in flight.
      setState(
        user && hasSessionHint()
          ? { status: 'authenticated', user, logoutStatus: 'idle' }
          : { status: 'anonymous', user: null, logoutStatus: 'idle' },
      );
    });

    const unsubscribe = subscribeSession((change) => {
      if (!change.hasSessionHint) {
        setState({ status: 'anonymous', user: null, logoutStatus: 'idle' });
        return;
      }
      // Login in another tab: this tab has no access token, so restore it.
      if (change.source === 'storage') {
        void restoreSession().then((user) => {
          if (active && user && hasSessionHint()) {
            setState({ status: 'authenticated', user, logoutStatus: 'idle' });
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
    setState({ status: 'authenticated', user, logoutStatus: 'idle' });
    return user;
  }, []);

  const signOut = useCallback(async () => {
    setState((current) => ({ ...current, logoutStatus: 'pending' }));
    try {
      // The API clears the HttpOnly cookie; JavaScript cannot remove it.
      await logoutRequest();
    } catch {
      // The server may still hold the cookie/session: keep the local session visible
      // and let the user retry instead of pretending logout completed.
      setState((current) => ({ ...current, logoutStatus: 'failed' }));
      return false;
    }
    clearSession();
    setState({ status: 'anonymous', user: null, logoutStatus: 'idle' });
    return true;
  }, []);

  const endLocalSession = useCallback(() => {
    clearSession();
    setState({ status: 'anonymous', user: null, logoutStatus: 'idle' });
  }, []);

  const setUser = useCallback((user: User) => {
    setState((current) => ({ ...current, status: 'authenticated', user }));
  }, []);

  const value = useMemo<SessionContextValue>(
    () => ({ ...state, signIn, signOut, endLocalSession, setUser }),
    [state, signIn, signOut, endLocalSession, setUser],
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
