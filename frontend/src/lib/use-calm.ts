import { useEffect, useSyncExternalStore } from "react";

const KEY = "calm";
const CHANGED = "calm-changed";

/** 保存できないブラウザの設定でも、画面は使えるようにする */
function read() {
  try {
    return localStorage.getItem(KEY) === "1";
  } catch {
    return false;
  }
}

function subscribe(onChange: () => void) {
  window.addEventListener(CHANGED, onChange);
  window.addEventListener("storage", onChange);
  return () => {
    window.removeEventListener(CHANGED, onChange);
    window.removeEventListener("storage", onChange);
  };
}

/** 画面の動きを減らすか。職員の好みなので、そのブラウザだけに覚える */
export function useCalm() {
  const isCalm = useSyncExternalStore(subscribe, read, () => false);
  useEffect(() => {
    document.documentElement.toggleAttribute("data-calm", isCalm);
  }, [isCalm]);
  function setCalm(next: boolean) {
    try {
      localStorage.setItem(KEY, next ? "1" : "0");
    } catch {
      // 覚えられないときは、何もしない
    }
    window.dispatchEvent(new Event(CHANGED));
  }
  return [isCalm, setCalm] as const;
}
