const KEY = "last-ward";

/** 前に開いた病棟。看護師は同じ病棟で働くことが多いので、次もそこから始める。覚えられないブラウザでは、初めの病棟になる */
export function readLastWard() {
  try {
    return localStorage.getItem(KEY);
  } catch {
    return null;
  }
}

export function rememberWard(wardId: number) {
  try {
    localStorage.setItem(KEY, String(wardId));
  } catch {
    // 覚えられないときは、何もしない
  }
}
