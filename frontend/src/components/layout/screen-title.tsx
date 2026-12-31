/** 一覧の上に置く見出し。右端に主な操作を置く。 */
export function ScreenTitle({
  title,
  note,
  children,
}: {
  title: string;
  note?: React.ReactNode;
  children?: React.ReactNode;
}) {
  return (
    <div className="mb-3.5 flex min-h-9.5 items-center gap-3.5">
      <h2 className="font-heading text-[1.375rem] font-semibold">{title}</h2>
      {note && <p className="text-xs text-muted-foreground">{note}</p>}
      <div className="ml-auto flex gap-2.5">{children}</div>
    </div>
  );
}
