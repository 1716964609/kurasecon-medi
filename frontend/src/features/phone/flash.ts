import { useSyncExternalStore } from "react";

let message: string | null = null;
let timer: ReturnType<typeof setTimeout> | undefined;
const listeners = new Set<() => void>();

const SHOWN_MS = 4_000;

function change(next: string | null) {
  message = next;
  listeners.forEach((listener) => listener());
}

/** 保存して次の画面に移ったあとに出す、短い知らせ */
export function showFlash(text: string) {
  clearTimeout(timer);
  change(text);
  timer = setTimeout(() => change(null), SHOWN_MS);
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export const useFlash = () =>
  useSyncExternalStore(
    subscribe,
    () => message,
    () => null,
  );
