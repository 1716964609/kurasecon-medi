import { keepPreviousData, useInfiniteQuery, useQueries, useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback } from "react";
import type { TypedDocumentString } from "@/gql/graphql";
import { ApiError, execute } from "./api";

type Options = {
  /** 必要な値がそろうまで読まないとき、false にする */
  enabled?: boolean;
  /** ほかの人の操作が映るように、この間隔（秒）で読み直す */
  pollSeconds?: number;
};

/** バックエンドから読む。条件を変えたときは、次が届くまで前の内容を見せる */
export function useData<Data, Variables>(
  document: TypedDocumentString<Data, Variables>,
  variables: Variables,
  { enabled, pollSeconds }: Options = {},
) {
  return useQuery<Data, ApiError>({
    queryKey: [document.toString(), variables],
    queryFn: () => execute(document, variables),
    enabled,
    refetchInterval: pollSeconds && pollSeconds * 1000,
    placeholderData: keepPreviousData,
  });
}

/** 同じ問い合わせを、条件を変えてまとめて読む。すべて届くまで data は空 */
export function useDataList<Data, Variables>(
  document: TypedDocumentString<Data, Variables>,
  variablesList: Variables[],
  { enabled }: Pick<Options, "enabled"> = {},
) {
  return useQueries({
    queries: variablesList.map((variables) => ({
      queryKey: [document.toString(), variables],
      queryFn: () => execute(document, variables),
      enabled,
    })),
    combine: (results) => ({
      data: results.every(({ data }) => data !== undefined) ? results.map(({ data }) => data as Data) : undefined,
      error: (results.find(({ error }) => error)?.error ?? null) as ApiError | null,
      refetch: () => Promise.all(results.map(({ refetch }) => refetch())),
    }),
  });
}

/**
 * 続きのある一覧を、少しずつ読む。next は、最後に届いた分から、続きを読むための条件を作る。続きがなければ空を返す。
 * 何かを書き込むと、読んだところまでをすべて読み直す
 */
export function usePages<Data, Variables extends object>(
  document: TypedDocumentString<Data, Variables>,
  variables: NoInfer<Variables>,
  next: (last: Data) => Partial<NoInfer<Variables>> | undefined,
  { enabled }: Pick<Options, "enabled"> = {},
) {
  const { data, ...query } = useInfiniteQuery({
    queryKey: [document.toString(), variables, "続きあり"],
    queryFn: ({ pageParam }) => execute(document, { ...variables, ...(pageParam as Partial<Variables>) }),
    initialPageParam: {} as Partial<Variables>,
    getNextPageParam: next,
    enabled,
    placeholderData: keepPreviousData,
  });
  return { ...query, error: query.error as ApiError | null, data: data?.pages };
}

/** 開いている画面の内容を、すべて読み直す。バックエンドが後ろで進めた処理が終わったときに使う */
export function useRefresh() {
  const client = useQueryClient();
  return useCallback(() => client.invalidateQueries(), [client]);
}

/**
 * 書き込む。終わったら、開いている画面の内容を読み直す。
 * 何度も書くものは、影響する問い合わせを affects に渡し、それだけを読み直す
 */
export function useAction() {
  const client = useQueryClient();
  return useCallback(
    async <Data, Variables>(
      document: TypedDocumentString<Data, Variables>,
      variables: Variables,
      affects?: { toString(): string }[],
    ) => {
      const data = await execute(document, variables);
      const keys = affects?.map(String);
      await client.invalidateQueries({ predicate: ({ queryKey }) => !keys || keys.includes(String(queryKey[0])) });
      return data;
    },
    [client],
  );
}
