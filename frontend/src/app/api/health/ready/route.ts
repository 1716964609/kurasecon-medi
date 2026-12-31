import { backendUrl } from "@/bff/backend";

const TIMEOUT_MS = 2_000;

/**
 * 利用者を受け入れられるか。リリースの切り替えと、外からの確認が見る。
 * バックエンドが準備できていて、同じ版のときだけ、準備完了とする。
 */
export async function GET() {
  const release = process.env.KURASECON_RELEASE ?? "development";
  const isReady = await fetch(`${backendUrl()}/health/ready`, {
    cache: "no-store",
    signal: AbortSignal.timeout(TIMEOUT_MS),
  })
    .then(async (response) => response.ok && (await response.json()).release === release)
    .catch(() => false);
  return Response.json(
    { status: isReady ? "ready" : "unavailable", release },
    { status: isReady ? 200 : 503, headers: { "Cache-Control": "no-store" } },
  );
}
