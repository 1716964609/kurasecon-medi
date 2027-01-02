import { useCallback, useState } from "react";

/** 要素の幅（px）。図の文字が重ならないように、出す数を決めるときに使う。測るまでは 0 */
export function useWidth() {
  const [width, setWidth] = useState(0);
  const ref = useCallback((element: Element | null) => {
    if (!element) return;
    const observer = new ResizeObserver(([entry]) => setWidth(entry.contentRect.width));
    observer.observe(element);
    return () => observer.disconnect();
  }, []);
  return [ref, width] as const;
}
