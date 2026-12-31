import "server-only";
import { NextResponse } from "next/server";
import { authHeaders, backendUrl, callAsStaff, readSession, renewSession } from "./backend";
import { NO_STORE, writeSession } from "./respond";
import type { Session } from "./session";

const PASSED_HEADERS = ["Content-Type", "Content-Length"];

/** ファイルの送受信だけは、GraphQL ではなく通常の HTTP でバックエンドに渡す（C-001） */
export async function forwardFile(path: string, init: RequestInit & { duplex?: "half" } = {}) {
  const send = (session: Session | null) =>
    fetch(`${backendUrl()}${path}`, {
      ...init,
      headers: { ...init.headers, ...authHeaders(session) },
      cache: "no-store",
    });

  const session = await readSession();
  /** cookie に書くもの（callAsStaff と同じ） */
  let changed: Session | null | undefined;
  let answer: Response;
  try {
    if (init.body) {
      // 送る中身は一度しか読めず、断られてからでは送り直せないので、期限を先に確かめる
      ({ session: changed } = await callAsStaff({ query: "{ home { staff { id } } }" }));
      answer = await send(changed ?? session);
    } else {
      answer = await send(session);
      if (answer.status === 401 && session) {
        const renewed = await renewSession(session);
        if ("accessToken" in renewed) {
          changed = renewed;
          answer = await send(renewed);
        }
      }
    }
  } catch {
    console.error("バックエンドとファイルを送受信できません");
    return NextResponse.json(
      { code: "UNAVAILABLE", reasons: ["サーバーにつながりません。少し待ってから、もう一度試してください"] },
      { status: 502, headers: NO_STORE },
    );
  }
  const headers = new Headers({ ...NO_STORE, "X-Content-Type-Options": "nosniff" });
  for (const name of PASSED_HEADERS) {
    const value = answer.headers.get(name);
    if (value) headers.set(name, value);
  }
  const response = new NextResponse(answer.body, { status: answer.status, headers });
  return writeSession(response, answer.status === 401 ? null : changed);
}
