import { forwardFile } from "@/bff/files";
import { refuseCrossSite } from "@/bff/respond";

/** ファイルを送る。返ってきた鍵を、続けて GraphQL の操作に渡す */
export async function POST(request: Request) {
  return (
    refuseCrossSite(request) ??
    forwardFile("/files", {
      method: "POST",
      headers: { "Content-Type": request.headers.get("Content-Type") ?? "" },
      body: request.body,
      // 大きなファイルをためずに、届いた分から送る
      duplex: "half",
    })
  );
}
