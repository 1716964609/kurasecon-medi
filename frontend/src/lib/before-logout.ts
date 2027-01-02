import { useEffect, useEffectEvent } from "react";

const tasks = new Set<() => Promise<unknown>>();

/** ログアウトの前に済ませること。ログアウトした後では、バックエンドに断られる */
export function useBeforeLogout(task: () => Promise<unknown>) {
  const run = useEffectEvent(task);
  useEffect(() => {
    const entry = () => run();
    tasks.add(entry);
    return () => {
      tasks.delete(entry);
    };
  }, []);
}

/** うまくいかないものがあっても、ログアウトは止めない */
export const runBeforeLogout = () => Promise.allSettled([...tasks].map((task) => task()));
