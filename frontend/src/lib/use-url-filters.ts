import { useSearchParams } from "next/navigation";

export const ALL = "すべて";

/** 絞り込みの条件と選択中の行を URL に置く。戻ったときに同じ一覧が開く（NFR-030）。 */
export function useUrlFilters() {
  const params = useSearchParams();

  function setParam(name: string, value: string | null) {
    const next = new URLSearchParams(window.location.search);
    if (value === null || value === ALL) next.delete(name);
    else next.set(name, value);
    const query = next.toString();
    window.history.replaceState(null, "", query ? `?${query}` : window.location.pathname);
  }

  return { params, setParam };
}
