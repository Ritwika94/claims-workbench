import { createContext, useContext } from 'react';
import type { Adjuster } from './api/types';

export interface Session { me: Adjuster; adjusters: Adjuster[] }
export const SessionContext = createContext<Session | null>(null);

export function useSession(): Session {
  const s = useContext(SessionContext);
  if (!s) throw new Error('useSession outside provider');
  return s;
}
