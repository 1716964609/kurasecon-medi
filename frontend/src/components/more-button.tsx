import { Button } from "@/components/ui/button";

/** 続きのある一覧の下に置く。続きがなければ何も出さない（usePages） */
export function MoreButton({
  query,
  children = "続きを見る",
}: {
  query: { hasNextPage: boolean; isFetchingNextPage: boolean; fetchNextPage: () => unknown };
  children?: string;
}) {
  if (!query.hasNextPage) return null;
  return (
    <Button
      variant="secondary"
      className="self-center"
      disabled={query.isFetchingNextPage}
      onClick={() => query.fetchNextPage()}
    >
      {children}
    </Button>
  );
}
