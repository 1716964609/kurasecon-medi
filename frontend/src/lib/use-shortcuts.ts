import { useEffect, useEffectEvent } from "react";

/** 画面のどこにいてもキーで操作できるようにする。文字の入力中と、重ねた表示が開いている間は効かない。 */
export function useShortcuts(actions: Record<string, () => void>) {
  const onKeyDown = useEffectEvent((event: KeyboardEvent) => {
    if (event.metaKey || event.ctrlKey || event.altKey || event.isComposing) return;
    const target = event.target as HTMLElement;
    if (target.closest("input, textarea, [role=combobox], [role=listbox], [role=dialog]")) return;
    const action = actions[event.key.toUpperCase()];
    if (!action) return;
    event.preventDefault();
    action();
  });

  useEffect(() => {
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);
}
