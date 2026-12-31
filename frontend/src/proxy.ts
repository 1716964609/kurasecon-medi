import { NextResponse, type NextRequest } from "next/server";
import { parseSession, SESSION_COOKIE } from "@/bff/session";

/** ログインしていない人が開ける画面 */
const PUBLIC_PAGES = ["/login", "/invitation"];

/**
 * ログインの状態に合う画面へ送る。ここで見るのは cookie があるかだけで、本人かどうかはバックエンドが毎回確かめる。
 */
export function proxy(request: NextRequest) {
  if (!process.env.BACKEND_URL) return NextResponse.next();

  const { pathname, searchParams } = request.nextUrl;
  // ヘルプセンターは、ログインの前でも、医療機関を選ぶ前でも読める
  if (pathname === "/help" || pathname.startsWith("/help/")) return NextResponse.next();
  const moveTo = (path: string) =>
    pathname === path ? NextResponse.next() : NextResponse.redirect(new URL(path, request.url));

  if (pathname === "/login" && searchParams.has("expired")) {
    const response = NextResponse.next();
    response.cookies.delete(SESSION_COOKIE);
    return response;
  }
  const session = parseSession(request.cookies.get(SESSION_COOKIE)?.value);
  if (!session) return PUBLIC_PAGES.includes(pathname) ? NextResponse.next() : moveTo("/login");
  if (session.institutionId === undefined) return moveTo("/institutions");
  return pathname === "/" || pathname === "/login" ? moveTo("/reception") : NextResponse.next();
}

export const config = {
  // api を含めると、送るファイルが 10 MB で切られる
  matcher: "/((?!api/|_next/|.*\\.[a-z0-9]+$).*)",
};
