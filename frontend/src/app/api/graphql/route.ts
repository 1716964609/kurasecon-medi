import { callAsStaff } from "@/bff/backend";
import { refuseCrossSite, respond } from "@/bff/respond";

/**
 * BFF の GraphQL。画面から受け取った操作に、ログイン中の人の情報を付けて、バックエンドに渡す（C-001）。
 * 業務の判断と検査はバックエンドだけで行い、ここには書かない。
 */
export async function POST(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const { query, variables } = await request.json();
  // トークンを扱う操作は /api/session だけが呼ぶ
  if (typeof query !== "string" || /accessToken|refreshToken/.test(query)) {
    return respond({ errors: [{ message: "この操作は使えません", extensions: { code: "FORBIDDEN" } }] });
  }
  const { result, session } = await callAsStaff({ query, variables });
  return respond(result, session);
}
