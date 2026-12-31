import { Notice } from "@/components/notice";
import type { ApiError } from "@/lib/api";

/** 読み終わるまでと、読めなかったときの表示。読み終わったら中身を出す */
export function Loaded<Data>({
  query,
  children,
}: {
  query: { data: Data | undefined; error: ApiError | null; refetch: () => unknown };
  children: (data: Data) => React.ReactNode;
}) {
  if (query.data !== undefined) return children(query.data);
  if (query.error) {
    return (
      <Notice
        tone="problem"
        title="読み込めませんでした"
        action="もう一度読み込む"
        onAction={() => query.refetch()}
        className="max-w-md"
      >
        {query.error.message}
      </Notice>
    );
  }
  return (
    <p role="status" className="px-1 py-3 text-muted-foreground">
      読み込んでいます。
    </p>
  );
}
