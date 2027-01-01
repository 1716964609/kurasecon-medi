import "server-only";
import { cookies } from "next/headers";
import { graphql } from "@/gql";
import type { RefreshLoginMutation } from "@/gql/graphql";
import type { GraphQLError } from "@/lib/api";
import { parseSession, SESSION_COOKIE, type Session } from "./session";
import { readVisitorId } from "./visitor";

const TIMEOUT_MS = 30_000;

/** バックエンドの場所。設定しないときは、画面を見本のデータだけで動かす */
export const backendUrl = () => process.env.BACKEND_URL;

export const readSession = async () => parseSession((await cookies()).get(SESSION_COOKIE)?.value);

/** ログイン中の人として、バックエンドを呼ぶためのヘッダー */
export function authHeaders(session: Session | null): Record<string, string> {
  return {
    ...(session && { Authorization: `Bearer ${session.accessToken}` }),
    ...(session?.institutionId !== undefined && { "X-Medical-Institution-Id": String(session.institutionId) }),
  };
}

export type GraphQLResult<Data> = { data?: Data | null; errors?: GraphQLError[] };

export type Operation = { query: string; variables?: Record<string, unknown> };

/** バックエンドの GraphQL を呼ぶ。つながらないときも、同じ形のエラーで返す。中身はログに出さない（NFR-022） */
export async function callBackend<Data>(operation: Operation, session: Session | null): Promise<GraphQLResult<Data>> {
  const visitorId = await readVisitorId();
  try {
    const response = await fetch(`${backendUrl()}/graphql`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...authHeaders(session),
        ...(visitorId && { "X-Visitor-Id": visitorId }),
      },
      body: JSON.stringify(operation),
      cache: "no-store",
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    return await response.json();
  } catch (error) {
    const isTimeout = error instanceof DOMException && error.name === "TimeoutError";
    console.error("バックエンドを呼べません：", isTimeout ? "時間切れ" : "接続できない");
    return {
      errors: [
        isTimeout
          ? {
              message: "時間がかかりすぎたので、待つのをやめました。登録されたかを確かめてから、やり直してください",
              extensions: { code: "TIMEOUT" },
            }
          : {
              message: "サーバーにつながりません。少し待ってから、もう一度試してください",
              extensions: { code: "UNAVAILABLE" },
            },
      ],
    };
  }
}

export const isUnauthenticated = (result: GraphQLResult<unknown>) =>
  result.errors?.some((error) => error.extensions?.code === "UNAUTHENTICATED") ?? false;

const REFRESH = graphql(`
  mutation RefreshLogin($refreshToken: String!) {
    refreshLogin(refreshToken: $refreshToken) {
      accessToken
    }
  }
`);

/** 新しいアクセストークンの入ったログイン情報。更新できなければ、その理由 */
export async function renewSession(session: Session): Promise<Session | GraphQLResult<never>> {
  const { refreshToken } = session;
  const { data, errors } = await callBackend<RefreshLoginMutation>(
    { query: REFRESH.toString(), variables: { refreshToken } },
    null,
  );
  return data ? { ...session, accessToken: data.refreshLogin.accessToken } : { errors };
}

/**
 * ログイン中の人として呼ぶ。アクセストークンが切れていたら、更新してもう一度だけ呼ぶ。
 * 切れていることは操作を始める前に分かるので、呼び直しても、二重に書き込むことはない。
 * session は cookie に書くもので、変えないときは undefined、もう使えないときは null
 */
export async function callAsStaff<Data>(
  operation: Operation,
): Promise<{ result: GraphQLResult<Data>; session?: Session | null }> {
  const session = await readSession();
  const result = await callBackend<Data>(operation, session);
  if (!session || !isUnauthenticated(result)) return { result };

  const renewed = await renewSession(session);
  if (!("accessToken" in renewed)) return { result: renewed, session: isUnauthenticated(renewed) ? null : undefined };
  const retried = await callBackend<Data>(operation, renewed);
  return { result: retried, session: isUnauthenticated(retried) ? null : renewed };
}
