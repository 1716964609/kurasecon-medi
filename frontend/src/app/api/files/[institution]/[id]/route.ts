import { forwardFile } from "@/bff/files";

/** ファイルを開く。鍵は「医療機関の番号/ファイルの番号」 */
export async function GET(_request: Request, { params }: RouteContext<"/api/files/[institution]/[id]">) {
  const { institution, id } = await params;
  if (!/^\d+$/.test(institution) || !/^[0-9a-f-]{36}$/.test(id)) return new Response(null, { status: 404 });
  return forwardFile(`/files/${institution}/${id}`);
}
