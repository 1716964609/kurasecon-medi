import "server-only";
import { NextResponse } from "next/server";
import type { GraphQLResult } from "./backend";
import { COOKIE_OPTIONS, formatSession, SESSION_COOKIE, type Session } from "./session";

/** 患者の情報を端末に残さない（NFR-021） */
export const NO_STORE = { "Cache-Control": "no-store" };

/** session を渡すと cookie を書き換え、null を渡すと消す */
export function writeSession(response: NextResponse, session?: Session | null) {
  if (session) response.cookies.set(SESSION_COOKIE, formatSession(session), COOKIE_OPTIONS);
  if (session === null) response.cookies.delete(SESSION_COOKIE);
  return response;
}

export const respond = (result: GraphQLResult<unknown>, session?: Session | null) =>
  writeSession(NextResponse.json(result, { headers: NO_STORE }), session);

/** ほかのサイトのページから送られた操作を断る（CSRF）。断るときだけ応答を返す */
export function refuseCrossSite(request: Request) {
  if (request.headers.get("Sec-Fetch-Site") === "same-origin") return null;
  return NextResponse.json(
    { errors: [{ message: "この画面からは操作できません", extensions: { code: "FORBIDDEN" } }] },
    { status: 403, headers: NO_STORE },
  );
}
