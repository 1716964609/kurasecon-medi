import { useEffect, useState } from "react";

/** 入力が止まってから変わる値。1 文字ごとに問い合わせないために使う */
export function useDebounced(value: string, milliseconds = 250) {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    const timer = setTimeout(() => setSettled(value), milliseconds);
    return () => clearTimeout(timer);
  }, [value, milliseconds]);
  return settled;
}
