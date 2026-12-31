export const SESSION_COOKIE = "kurasecon-session";

export type Institution = { id: number; name: string };

/** ログイン中の人の情報。トークンは HttpOnly の cookie だけに置き、画面の JavaScript には渡さない */
export type Session = {
  /** 1 時間で切れる */
  accessToken: string;
  /** accessToken を新しくするためのもの。ログインから 12 時間で切れる（BR-274） */
  refreshToken: string;
  /** 働ける医療機関。選び直すときにも使う */
  institutions: Institution[];
  /** 選んだ医療機関。まだ選んでいなければ空 */
  institutionId?: number;
};

/**
 * 期限を付けないので、ブラウザを閉じると消える。
 * 所属していない医療機関の番号に書き換えられても、バックエンドが毎回確かめて断る（NFR-011）。
 */
export const COOKIE_OPTIONS = {
  httpOnly: true,
  secure: process.env.NODE_ENV === "production",
  sameSite: "lax",
  path: "/",
} as const;

export const formatSession = (session: Session) => Buffer.from(JSON.stringify(session)).toString("base64url");

export function parseSession(cookie: string | undefined): Session | null {
  if (!cookie) return null;
  try {
    const session = JSON.parse(Buffer.from(cookie, "base64url").toString()) as Partial<Session>;
    return session.accessToken && session.refreshToken && Array.isArray(session.institutions)
      ? (session as Session)
      : null;
  } catch {
    return null;
  }
}
