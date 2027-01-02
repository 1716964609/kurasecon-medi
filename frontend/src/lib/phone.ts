/** 画面の大きさの選び方を覚える cookie。なければ、端末の種類で決める */
export const VIEW_COOKIE = "kurasecon-view";
export type View = "phone" | "desktop";

/** スマートフォンか。iPad と Android のタブレットは、パソコンと同じ画面を使う */
export const isPhoneAgent = (userAgent: string | null) => /iPhone|iPod|Android.+Mobile/.test(userAgent ?? "");

/** ブラウザを閉じるまで、この大きさの画面にする */
export function rememberView(view: View) {
  document.cookie = `${VIEW_COOKIE}=${view}; path=/; samesite=lax`;
}

/** これより狭い端末では、スマートフォン向けの画面に戻れるようにする（px） */
export const PHONE_WIDTH = 640;
