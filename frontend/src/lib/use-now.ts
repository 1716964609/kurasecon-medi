import { useSyncExternalStore } from "react";

function subscribe(onChange: () => void) {
  const timer = setInterval(onChange, 10_000);
  return () => clearInterval(timer);
}

const now = () => new Date().toLocaleString("sv-SE", { timeZone: "Asia/Tokyo" }).replace(" ", "T").slice(0, 16);

/** 日本時間の今。例：2027-03-09T10:30。サーバーで先に作るページには入れられないので、そのときは空 */
export function useNow() {
  return useSyncExternalStore(subscribe, now, () => null);
}
