import { useEffect, useRef } from 'react';
import { useNavigate } from 'react-router';
import { useCielAccount } from '@/account/cielAccount';

/** Where the Ciel server sends a browser back after sign-in (`/auth/callback?code&state`). */
export default function AuthCallbackPage() {
  const navigate = useNavigate();
  const complete = useCielAccount((s) => s.complete);
  const started = useRef(false);

  useEffect(() => {
    if (started.current) return; // StrictMode runs effects twice; a code is single use
    started.current = true;
    void complete(new URLSearchParams(location.search)).then((to) => navigate(to, { replace: true }));
  }, [complete, navigate]);

  return <p className="p-8 type-body text-secondary">Signing in…</p>;
}
