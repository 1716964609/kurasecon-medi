import type { TypedDocumentString } from "@/gql/graphql";
import type { GuideAnswer } from "@/guide/ask";
import { toHalfWidth } from "./format";
import { openFresh } from "./navigation";

// ブラウザから BFF を呼ぶ。バックエンドには直接つながない

export type ErrorCode =
  | "UNAUTHENTICATED"
  | "FORBIDDEN"
  | "NOT_FOUND"
  | "INVALID"
  | "CONFLICT"
  /** 注意を確かめて送り直せば、続けられる */
  | "NEEDS_CONFIRMATION"
  | "INTERNAL"
  | "TIMEOUT"
  | "UNAVAILABLE";

export type GraphQLError = {
  message: string;
  extensions?: { code?: ErrorCode; reasons?: string[]; rule?: string };
};

/** 利用者に見せられる理由を持つエラー */
/** 仕様の番号は、利用者には見せない */
export const withoutRuleNumbers = (text: string) => toHalfWidth(text.replace(/（(UC|BR)-\d+）/g, ""));

export class ApiError extends Error {
  /** 問題が複数あるときは、すべて入る（NFR-031） */
  readonly reasons: string[];

  constructor(
    readonly code: ErrorCode,
    reasons: string[],
  ) {
    const texts = reasons.map(withoutRuleNumbers);
    super(texts.map((text) => `${text}。`).join(""));
    this.reasons = texts;
  }
}

const UNAVAILABLE = "つながりません。ネットワークを確かめてから、もう一度試してください";

async function send(path: string, init: RequestInit): Promise<Response> {
  try {
    return await fetch(path, init);
  } catch {
    throw new ApiError("UNAVAILABLE", [UNAVAILABLE]);
  }
}

async function call<Data>(
  path: string,
  method: "POST" | "PUT" | "DELETE",
  body?: unknown,
  keepalive?: boolean,
): Promise<Data> {
  const response = await send(path, {
    method,
    keepalive,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  const { data, errors }: { data?: Data; errors?: GraphQLError[] } = await response
    .json()
    .catch(() => ({ errors: [{ message: UNAVAILABLE, extensions: { code: "UNAVAILABLE" } }] }));
  if (errors?.length) {
    throw new ApiError(
      errors[0].extensions?.code ?? "INTERNAL",
      errors.flatMap((error) => (error.extensions?.reasons?.length ? error.extensions.reasons : [error.message])),
    );
  }
  return data as Data;
}

const returnToLogin = () => openFresh("/login?expired=1");

/**
 * GraphQL の操作を送る。ログインの期限が切れていたら、ログインに戻す。
 * ページを閉じるときに送るものは、keepalive を付けると最後まで届く
 */
export async function execute<Data, Variables>(
  document: TypedDocumentString<Data, Variables>,
  variables: Variables,
  { keepalive }: { keepalive?: boolean } = {},
): Promise<Data> {
  try {
    return await call<Data>("/api/graphql", "POST", { query: document.toString(), variables }, keepalive);
  } catch (error) {
    if (error instanceof ApiError && error.code === "UNAUTHENTICATED") returnToLogin();
    throw error;
  }
}

export type LoginInput = { email: string; password: string; otp: string };

/** 使う医療機関をまだ選んでいなければ、needsInstitution が true になる */
export const login = (input: LoginInput) => call<{ needsInstitution: boolean }>("/api/session", "POST", input);
/** 準備した職員でログインする（S01 の「パスワードなしで試す」） */
export const loginAsDemo = (occupation: string) => call("/api/session/demo", "POST", { occupation });
/** 準備した職員か。注射の実施で、パスワードを入れずに確かめられる */
export async function isDemoStaff(): Promise<boolean> {
  const response = await send("/api/session/demo/performer", {});
  return response.ok && (await response.json()).isDemo;
}
export const verifyPerformerAsDemo = () => call<{ verifyPerformer: string }>("/api/session/demo/performer", "POST");
export const selectInstitution = (institutionId: number) => call("/api/session", "PUT", { institutionId });
export const logout = () => call("/api/session", "DELETE");

/** 手引きの「AI に聞く」。pathname は、今いる画面。近い説明を選ぶために使う */
export const askGuide = (input: { question: string; pathname: string; role?: string }) =>
  call<GuideAnswer>("/api/guide", "POST", input);

export type StoredFile = { key: string; mimeType: string; size: number };

/** ファイルを送り、置いた場所の鍵を受け取る */
export async function uploadFile(file: File): Promise<StoredFile> {
  const response = await send("/api/files", { method: "POST", headers: { "Content-Type": file.type }, body: file });
  const answer = await response.json();
  if (response.ok) return answer;
  if (response.status === 401) returnToLogin();
  throw new ApiError(answer.code, answer.reasons);
}

export const fileUrl = (key: string) => `/api/files/${key}`;
