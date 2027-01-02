import {
  BandageIcon,
  CalculatorIcon,
  CarIcon,
  ChartLineIcon,
  FolderOpenIcon,
  IdCardIcon,
  NotebookPenIcon,
  PillBottleIcon,
  StethoscopeIcon,
  type LucideIcon,
} from "lucide-react";

/** カルテの見出しの絵。一覧の右の紙と、カルテの見出しで同じものを使い、行き先が分かるようにする */
export const PATIENT_TAB_ICONS: Record<string, LucideIcon> = {
  外来: StethoscopeIcon,
  記録: NotebookPenIcon,
  データ: ChartLineIcon,
  疾患: BandageIcon,
  オーダー: PillBottleIcon,
  会計: CalculatorIcon,
  交通事故: CarIcon,
  個人: IdCardIcon,
  ファイル: FolderOpenIcon,
};
