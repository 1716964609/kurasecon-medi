"use client";

import { createContext, useContext, useState } from "react";
import { initialData, type FakeData } from "./data";

type Store = {
  data: FakeData;
  update: (change: (data: FakeData) => Partial<FakeData>) => void;
};

const StoreContext = createContext<Store | null>(null);

/**
 * API の代わり。画面を移っても同じデータを見せるために、一か所で持つ。
 * ブラウザのディスクには保存しない（NFR-021）。API ができたら src/fake/ ごと消す。
 */
export function FakeStoreProvider({ children }: { children: React.ReactNode }) {
  const [data, setData] = useState(initialData);
  const [store] = useState(() => ({
    update: (change: (data: FakeData) => Partial<FakeData>) =>
      setData((current) => ({ ...current, ...change(current) })),
  }));

  return <StoreContext value={{ data, update: store.update }}>{children}</StoreContext>;
}

export function useFakeStore() {
  const store = useContext(StoreContext);
  if (!store) throw new Error("FakeStoreProvider の中で使ってください");
  return store;
}

/** 数字でない番号（見本の項目の名前など）は数えない */
export function nextId(records: { id: string }[]) {
  return String(Math.max(0, ...records.map((record) => Number(record.id)).filter(Number.isFinite)) + 1);
}
