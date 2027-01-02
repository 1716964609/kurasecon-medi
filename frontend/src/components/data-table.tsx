import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { cn } from "@/lib/utils";

export type Column<Row> = {
  header: React.ReactNode;
  /** header が文字でないときの目印 */
  key?: string;
  /** Tailwind の幅。省くと残りの幅を使う */
  width?: string;
  align?: "right";
  wrap?: boolean;
  cell: (row: Row) => React.ReactNode;
};

const keyOf = <Row,>(column: Column<Row>) => column.key ?? String(column.header);

/** 一覧の表。行を選ぶと右の操作欄が変わる。checked を渡すと、左端にまとめて選ぶ欄が出る。 */
export function DataTable<Row extends { id: string }>({
  rows,
  columns,
  /** 行を選ぶボタンの文字。省くと行は選べない */
  title,
  titleHeader = "名称",
  detail,
  selectedId,
  onSelect,
  number,
  checked,
  onCheck,
  empty = "この条件に合うものはありません。",
}: {
  rows: Row[];
  columns: Column<Row>[];
  /** 患者番号など、行を見分ける番号。縦にそろえて、名前の左に出す。名前は途中で折り返さない */
  number?: (row: Row) => React.ReactNode;
  title?: (row: Row) => string;
  titleHeader?: string;
  detail?: (row: Row) => React.ReactNode;
  selectedId?: string;
  onSelect?: (id: string) => void;
  checked?: string[];
  onCheck?: (ids: string[]) => void;
  empty?: string;
}) {
  if (rows.length === 0) {
    return <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">{empty}</p>;
  }
  const allChecked = checked !== undefined && rows.every((row) => checked.includes(row.id));

  return (
    <Table>
      <TableHeader>
        <TableRow className="hover:bg-transparent">
          {checked && (
            <TableHead className="w-10">
              <Check
                label="すべて選ぶ"
                checked={allChecked}
                onChange={(on) => onCheck?.(on ? rows.map((row) => row.id) : [])}
              />
            </TableHead>
          )}
          {number && <TableHead className="w-16">番号</TableHead>}
          {title && <TableHead>{titleHeader}</TableHead>}
          {columns.map((column) => (
            <TableHead key={keyOf(column)} className={cn(column.width, column.align === "right" && "text-right")}>
              {column.header}
            </TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((row) => (
          <TableRow
            key={row.id}
            data-state={row.id === selectedId ? "selected" : undefined}
            data-picked={row.id === selectedId || undefined}
            className={cn(onSelect && "cursor-pointer")}
            onClick={() => onSelect?.(row.id)}
          >
            {checked && (
              <TableCell onClick={(event) => event.stopPropagation()}>
                <Check
                  label={`${title?.(row) ?? row.id}を選ぶ`}
                  checked={checked.includes(row.id)}
                  onChange={(on) => onCheck?.(on ? [...checked, row.id] : checked.filter((id) => id !== row.id))}
                />
              </TableCell>
            )}
            {number && <TableCell className="whitespace-normal tabular-nums">{number(row)}</TableCell>}
            {title && (
              <TableCell className="whitespace-normal">
                {onSelect ? (
                  <button
                    type="button"
                    aria-pressed={row.id === selectedId}
                    className={cn(
                      "mr-3 rounded-sm text-left text-[0.9375rem] font-bold outline-none focus-visible:ring-2 focus-visible:ring-ring",
                      number && "whitespace-nowrap",
                    )}
                  >
                    {title(row)}
                  </button>
                ) : (
                  <span className={cn("mr-3 font-bold", number && "whitespace-nowrap")}>{title(row)}</span>
                )}
                {detail && <span className="text-xs text-muted-foreground">{detail(row)}</span>}
              </TableCell>
            )}
            {columns.map((column) => (
              <TableCell
                key={keyOf(column)}
                className={cn(column.align === "right" && "text-right", column.wrap && "whitespace-normal")}
              >
                {column.cell(row)}
              </TableCell>
            ))}
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

export function Check({
  label,
  checked,
  disabled,
  onChange,
}: {
  label: string;
  checked: boolean;
  disabled?: boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <input
      type="checkbox"
      aria-label={label}
      className="size-4.5 align-middle accent-primary"
      checked={checked}
      disabled={disabled}
      onChange={(event) => onChange(event.target.checked)}
    />
  );
}
