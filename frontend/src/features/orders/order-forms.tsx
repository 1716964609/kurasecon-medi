import type { Choice } from "@/components/form";
import { SEPARATOR, YES, type FormField, type FormValues } from "@/components/form-dialog";
import type { OrderMastersQuery, RpItemInput } from "@/gql/graphql";
import { toLocal, toOffset } from "@/lib/format";
import { AccountingItemSearch, formsOf, MedicineSearch, PhysiologicalTestSearch, settingOf } from "./item-search";
import type { OrderInputs } from "./order-actions";
import { plain } from "./order-summary";
import type { Content, OrderKind, OrderView, RpView } from "./order-view";
import { idIn, parsePicked, PickedItems, type PickedItem } from "./picked-items";
import { parseValues, SectionValues } from "./section-choice";

// D08 のうち、処方以外の 8 種類。どれも同じ部品（FormDialog）で入力し、違いはこの表だけで表す（NFR-032）

export type FormOrderKind = Exclude<OrderKind, "処方">;

export type OrderFormContext = {
  /** 選べるものを決める日 */
  on: string;
  now: string;
  isInpatient: boolean;
  masters: OrderMastersQuery | undefined;
  /** 直すときと複製するときの、元のオーダー */
  source?: OrderView;
  /** 元のオーダーを直すか。false なら、新しく出す */
  isChange: boolean;
};

type OrderForm<Kind extends FormOrderKind> = {
  description?: string;
  fields: (context: OrderFormContext) => FormField[];
  /** 新しく出すときの、日付のほかの初期値 */
  initial?: FormValues;
  /** 直すときに、オーダーを入力の値に戻す。日付と備考は、どの種類でも同じなので書かない */
  values: (content: OrderView["content"], context: OrderFormContext) => FormValues;
  validate?: (values: FormValues, context: OrderFormContext) => Record<string, string | undefined>;
  onValuesChange?: (values: FormValues, changed: string) => FormValues;
  input: (values: FormValues, context: OrderFormContext) => OrderInputs[Kind];
};

const text = (value: string | undefined) => value || null;
const number = (value: string | undefined) => (value ? Number(value) : null);
const check = (value: boolean) => (value ? YES : "");
const show = (value: string | number | null) => (value === null ? "" : String(value));

type Named = { id: number; name: string };
const toChoice = ({ id, name }: Named): Choice => ({ value: String(id), label: name });
/** 候補から外れた古い値も、直すときに消えないようにする */
const withCurrent = (options: string[], current: string | null | undefined) =>
  !current || options.includes(current) ? options : [current, ...options];

const START_DATE: FormField = { name: "startDate", label: "開始日", type: "date", required: true, width: "half" };
const NOTE: FormField = { name: "note", label: "備考", maxLength: 500 };
const MEALS = ["朝", "昼", "夕"];
const isDone = (v: FormValues) => v.isDone === YES;

const hasError = (items: PickedItem[]) => items.some((item) => !(Number(item.quantity) > 0));
const TECHNIQUES = ["点滴注射", "静脈内注射", "皮下注射", "筋肉内注射"];

/** 選んだ薬を、前と同じものなら前の指定（持参薬など）を残して、入力の形にする */
function toRpItems(value: string, isWardStock: boolean, previous: RpView | undefined): RpItemInput[] {
  return parsePicked(value).map(({ key, unit, quantity }) => {
    const old = previous?.items.find((item) => keyOfRpItem(item) === key)?.item;
    return {
      facilityMedicineId: number(idIn(key, "medicine") ?? ""),
      equipmentCode: idIn(key, "equipment"),
      dose: quantity ?? "",
      unit,
      isBroughtIn: old?.isBroughtIn,
      isWardStock: isWardStock || old?.isWardStock,
      comment: old?.comment,
    };
  });
}

const keyOfRpItem = ({ item, code }: RpView["items"][number]) =>
  item.facilityMedicineId ? `medicine:${item.facilityMedicineId}` : `equipment:${code}`;

const injectionOf = (source: OrderView | undefined) =>
  source?.content.__typename === "Injection" ? source.content.rps : [];

/** 直さない Rp を、そのまま送り直す形にする */
function keepRp(view: RpView): OrderInputs["注射"]["rps"][number] {
  const { injectionTechnique, infusionRate, usageNote, intervalDays, isSlidingScale } = view.rp;
  const items = view.items.map((item) => ({ key: keyOfRpItem(item), name: "", ...quantityOf(item.item) }));
  return {
    injectionTechnique,
    infusionRate,
    usageNote,
    intervalDays,
    isSlidingScale,
    timings: view.timings,
    items: toRpItems(JSON.stringify(items), false, view),
  };
}

const quantityOf = ({ dose, unit }: { dose: string; unit: string }) => ({ quantity: plain(dose), unit });

const methodOf = (v: FormValues, masters: OrderMastersQuery | undefined) =>
  masters?.imagingDevices.find(({ id }) => String(id) === v.device)?.method;
const isScan = (method: string | undefined) => method === "CT" || method === "MRI";

const ADDITION_REASONS = ["発症日", "手術日", "急性増悪日"];
const isAdditionTarget = (v: FormValues) => v.additionTarget === "対象";

/** 急性期の対象の状態（BR-261） */
const ACUTE_STATES = {
  ア: "日常生活の能力が相当に低下している",
  イ: "重度の認知症で介助が必要",
  ウ: "特別な管理が必要な処置を受けている",
  エ: "感染対策が特に必要な感染症、またはその疑い",
};

/** 早期、初期、急性期、休日の加算に使う項目（BR-104、BR-259～262） */
const ADDITION_FIELDS: FormField[] = [
  {
    name: "additionTarget",
    label: "早期、初期、急性期、休日の加算",
    type: "select",
    options: ["対象", "対象外"],
    width: "half",
  },
  {
    name: "earlyAdditionAdmissionDate",
    label: "入院日（転院なら前の病院）",
    type: "date",
    width: "half",
    when: isAdditionTarget,
  },
  {
    name: "additionStartReason",
    label: "加算の起算日の種別",
    type: "select",
    options: ADDITION_REASONS,
    width: "half",
    when: isAdditionTarget,
  },
  { name: "additionStartDate", label: "加算の起算日", type: "date", width: "half", when: isAdditionTarget },
  {
    name: "acutePeriods",
    label: "急性期の対象の状態",
    type: "rows",
    columns: [
      {
        name: "state",
        label: "状態",
        type: "select",
        options: Object.entries(ACUTE_STATES).map(([value, label]) => ({ value, label: `${value}：${label}` })),
        required: true,
      },
      { name: "startedOn", label: "開始日", type: "date", required: true, width: "third" },
      { name: "endedOn", label: "終了日", type: "date", width: "third", when: (v) => v.isSuspected !== YES },
      { name: "isSuspected", label: "疑い（初日だけ）", type: "check", width: "third", when: (v) => v.state === "エ" },
    ],
    when: isAdditionTarget,
  },
];

export const ORDER_FORMS: { [Kind in FormOrderKind]: OrderForm<Kind> } = {
  注射: {
    description: "目的の違う注射は、オーダーを分けてください。",
    fields: ({ on, isInpatient, source, isChange }) => [
      // 病棟の配置薬を先に使ったとき、オーダーと実施の記録を同時に作る（UC-037 の A2）
      ...(isInpatient && !isChange
        ? ([
            { name: "isDone", label: "もう投薬した（オーダーと実施の記録を同時に作る）", type: "check" },
            {
              name: "performedAt",
              label: "実施日時",
              type: "datetime-local",
              required: true,
              width: "half",
              when: isDone,
            },
            {
              name: "unverifiedReason",
              label: "バーコードで確かめていない理由",
              required: true,
              width: "half",
              when: isDone,
            },
          ] satisfies FormField[])
        : []),
      { ...START_DATE, when: (v) => !isDone(v) },
      {
        name: "days",
        label: "期間",
        type: "number",
        unit: "日間",
        required: true,
        width: "half",
        when: (v) => !isDone(v),
      },
      {
        name: "items",
        label: "薬剤と 1 回の用量",
        type: "custom",
        required: true,
        render: ({ id, value, invalid, onChange }) => (
          <PickedItems
            value={value}
            quantityLabel="1 回の用量"
            search={(add) => (
              <MedicineSearch
                id={id}
                on={on}
                invalid={invalid}
                accepts={(medicine) => formsOf(medicine).includes("注射") && !medicine.facilityMedicine.bloodKind}
                onSelect={({ facilityMedicine: { id, name, unit } }) => add({ key: `medicine:${id}`, name, unit })}
              />
            )}
            onChange={onChange}
          />
        ),
      },
      {
        name: "technique",
        label: "手技",
        type: "select",
        options: withCurrent(TECHNIQUES, injectionOf(source)[0]?.rp.injectionTechnique),
        required: true,
        width: "half",
      },
      { name: "infusionRate", label: "速度", placeholder: "例：60mL/h", width: "half" },
      {
        name: "timings",
        label: "投与の時刻か時点",
        type: "rows",
        columns: [
          { name: "scheduledTime", label: "時刻", type: "time", width: "half" },
          { name: "timing", label: "時点", type: "select", options: ["起床時", ...MEALS, "眠前"], width: "half" },
        ],
        when: (v) => !isDone(v),
      },
      {
        name: "intervalDays",
        label: "隔日のとき、間に空ける日数",
        type: "number",
        unit: "日",
        width: "half",
        when: (v) => !isDone(v),
      },
      { ...NOTE, width: "half" },
    ],
    initial: { days: "1", timings: "[{}]", unverifiedReason: "病棟の配置薬を先に使ったため" },
    values: (content) => {
      const [first] = (content as Content<"Injection">).rps;
      const picked = first.items.map((item) => ({ key: keyOfRpItem(item), name: item.name, ...quantityOf(item.item) }));
      return {
        days: show(first.rp.days),
        items: JSON.stringify(picked),
        technique: first.rp.injectionTechnique ?? "",
        infusionRate: first.rp.infusionRate ?? "",
        timings: JSON.stringify(
          first.timings.map(({ scheduledTime, timing }) => ({
            scheduledTime: scheduledTime ?? "",
            timing: timing ?? "",
          })),
        ),
        intervalDays: show(first.rp.intervalDays),
      };
    },
    validate: ({ items }) => ({
      items: hasError(parsePicked(items)) ? "用量を入れてください。" : undefined,
    }),
    input: (values, { source }) => {
      const [first, ...others] = injectionOf(source);
      const timings: FormValues[] = values.timings ? JSON.parse(values.timings) : [];
      return {
        days: isDone(values) ? 1 : Number(values.days),
        rps: [
          {
            items: toRpItems(values.items, isDone(values), first),
            injectionTechnique: values.technique,
            infusionRate: text(values.infusionRate),
            intervalDays: number(values.intervalDays),
            timings: timings.map(({ scheduledTime, timing }) => ({
              scheduledTime: text(scheduledTime),
              timing: text(timing) as "朝" | null,
            })),
            usageNote: first?.rp.usageNote,
            isSlidingScale: first?.rp.isSlidingScale,
          },
          ...others.map(keepRp),
        ],
        administration: isDone(values)
          ? { performedAt: toOffset(values.performedAt), comment: values.unverifiedReason }
          : null,
      };
    },
  },

  検体検査: {
    fields: ({ masters }) => [
      { ...START_DATE, label: "採取日" },
      { name: "isUrgent", label: "至急", type: "check", width: "half" },
      { name: "tests", label: "検査項目", type: "multi", ...groupTests(masters?.labTests ?? []), required: true },
    ],
    values: (content) => {
      const { tests } = content as Content<"LabTestContent">;
      return {
        tests: tests.map(({ labTest }) => labTest.id).join(SEPARATOR),
        isUrgent: check(tests.some(({ item }) => item.isUrgent)),
      };
    },
    input: ({ tests, isUrgent }) => ({
      items: tests.split(SEPARATOR).map((id) => ({ labTestId: Number(id), isUrgent: isUrgent === YES })),
    }),
  },

  生体検査: {
    fields: ({ on, isInpatient }) => [
      { ...START_DATE, label: "実施日", when: (v) => v.undecided !== YES },
      { name: "undecided", label: "日付未定", type: "check", width: "half" },
      {
        name: "items",
        label: "検査項目",
        type: "custom",
        required: true,
        render: ({ id, value, invalid, onChange }) => (
          <PickedItems
            value={value}
            noteLabel="備考"
            search={(add) => (
              <PhysiologicalTestSearch
                id={id}
                on={on}
                setting={settingOf(isInpatient)}
                invalid={invalid}
                onSelect={({ key, name }) => add({ key, name })}
              />
            )}
            onChange={onChange}
          />
        ),
      },
    ],
    values: (content) => ({
      items: JSON.stringify(
        (content as Content<"PhysiologicalContent">).procedures.map(({ item, procedure: { code, name } }) => ({
          key: `procedure:${code}`,
          name,
          note: item.comment ?? "",
        })),
      ),
    }),
    input: ({ items }) => ({
      items: parsePicked(items).map(({ key, note }) => ({
        procedureCode: idIn(key, "procedure") ?? "",
        comment: text(note),
      })),
    }),
  },

  照射: {
    description: "装置が違うときは、オーダーを 1 件ずつ分けてください。両側とも悪いときは、右と左を分けます。",
    fields: ({ on, masters }) => {
      const { imagingDevices: devices = [], imagingOptions: options = [] } = masters ?? {};
      const isXray = (v: FormValues) => {
        const method = methodOf(v, masters);
        return !!method && method !== "透視" && !isScan(method);
      };
      const needsContrast = (v: FormValues) => methodOf(v, masters) === "造影剤使用撮影";
      return [
        { ...START_DATE, label: "実施日" },
        {
          name: "device",
          label: "装置",
          type: "select",
          options: devices.map(toChoice),
          required: true,
          width: "half",
        },
        ...devices.flatMap((device): FormField[] => {
          // 乳房撮影のように、専用のものがあれば、それだけを出す
          const usable = (kind: "部位" | "方向" | "条件") => {
            const all = options.filter((o) => o.kind === kind && (!o.method || o.method === device.method));
            const own = all.filter((o) => o.method);
            return own.length > 0 ? own : all;
          };
          const names = (kind: "方向" | "条件") => usable(kind).map(({ name }) => name);
          const isChosen = (v: FormValues) => v.device === String(device.id);
          const [directions, conditions] = [names("方向"), names("条件")];
          return [
            {
              name: "part",
              label: "部位",
              type: "select",
              options: usable("部位").map(toChoice),
              required: true,
              width: "half",
              when: isChosen,
            },
            {
              name: "directions",
              label: "方向",
              type: "multi",
              options: directions,
              when: (v) => isChosen(v) && isXray(v) && directions.length > 0,
            },
            {
              name: "condition",
              label: "撮影条件",
              type: "multi",
              options: conditions,
              when: (v) => isChosen(v) && conditions.length > 0,
            },
          ];
        }),
        {
          name: "side",
          label: "左右",
          type: "select",
          options: ["右", "左", "両側"],
          required: true,
          width: "half",
          when: (v) => options.some(({ id, hasLaterality }) => String(id) === v.part && hasLaterality),
        },
        { name: "imageCount", label: "枚数", type: "number", unit: "枚", required: true, width: "half", when: isXray },
        {
          name: "contrastMethod",
          label: "造影の方法",
          type: "select",
          // 手技料を別に算定しないときも、選んでもらう（BR-258）
          options: ["点滴注射", "動脈注射", "注腸", "その他の注入", "嚥下造影", "手技なし"],
          required: true,
          width: "half",
          when: needsContrast,
        },
        ...[true, false].map((required): FormField => ({
          name: "contrast",
          label: required ? "造影剤と量" : "造影剤と量（使うときだけ）",
          type: "custom",
          required,
          render: ({ id, value, invalid, onChange }) => (
            <PickedItems
              value={value}
              quantityLabel="量"
              search={(add) =>
                // 造影剤は 1 種類だけ
                !value && (
                  <MedicineSearch
                    id={id}
                    on={on}
                    invalid={invalid}
                    accepts={({ facilityMedicine }) => !facilityMedicine.bloodKind}
                    onSelect={({ facilityMedicine: { id, name, unit } }) => add({ key: `medicine:${id}`, name, unit })}
                  />
                )
              }
              onChange={onChange}
            />
          ),
          when: (v) => (required ? needsContrast(v) : isScan(methodOf(v, masters))),
        })),
        { name: "supplement", label: "補足", maxLength: 500 },
      ];
    },
    values: (content) => {
      const { imaging: v, contrastMedicine: medicine } = content as Content<"ImagingContent">;
      const contrast = medicine && {
        key: `medicine:${medicine.id}`,
        name: medicine.name,
        unit: medicine.unit,
        quantity: plain(v.contrastQuantity ?? "0"),
      };
      return {
        device: show(v.imagingDeviceId),
        part: show(v.bodyPartOptionId),
        side: v.laterality ?? "",
        directions: v.directions ?? "",
        imageCount: show(v.imageCount),
        condition: v.condition ?? "",
        contrastMethod: v.contrastMethod ?? "",
        contrast: contrast ? JSON.stringify([contrast]) : "",
        supplement: v.supplement ?? "",
      };
    },
    // 枚数は、方向の数から始める。両側なら 2 倍にする（BR-257）
    onValuesChange: (values, changed) => {
      if (changed === "device") {
        return { startDate: values.startDate, device: values.device, supplement: values.supplement ?? "" };
      }
      const next = changed === "part" ? { ...values, side: "" } : values;
      return ["part", "directions", "side"].includes(changed) ? { ...next, imageCount: imageCountOf(next) } : next;
    },
    validate: ({ contrast }) => ({
      contrast: hasError(parsePicked(contrast)) ? "造影剤の量を入れてください。" : undefined,
    }),
    input: (v) => {
      const [contrast] = parsePicked(v.contrast);
      return {
        imagingDeviceId: Number(v.device),
        bodyPartOptionId: Number(v.part),
        laterality: text(v.side) as "右" | null,
        directions: v.directions ? v.directions.split(SEPARATOR) : [],
        imageCount: number(v.imageCount),
        condition: text(v.condition),
        contrastMethod: text(v.contrastMethod) as "点滴注射" | null,
        contrastMedicineId: contrast ? number(idIn(contrast.key, "medicine") ?? "") : null,
        contrastQuantity: contrast?.quantity ?? null,
        supplement: text(v.supplement),
      };
    },
  },

  リハビリ: {
    fields: ({ isInpatient, masters }) => [
      {
        name: "category",
        label: "疾患別の区分",
        type: "select",
        options: ["心大血管", "脳血管", "廃用症候群", "運動器", "呼吸器"],
        required: true,
        width: "half",
      },
      {
        name: "disease",
        label: "診断名",
        type: "select",
        options: diseaseChoices(masters),
        placeholder: "登録した傷病名から選ぶ",
        required: true,
        width: "half",
      },
      {
        name: "startReason",
        label: "起算日の種別",
        type: "select",
        options: [...ADDITION_REASONS, "治療開始日"],
        required: true,
        width: "half",
      },
      { name: "countedFrom", label: "起算日", type: "date", required: true, width: "half" },
      ...THERAPIES.flatMap(({ name, label, placeholder }): FormField[] => [
        { name, label, type: "check", width: "third" },
        {
          name: `${name}Content`,
          label: `${label}の内容と備考`,
          placeholder,
          maxLength: 500,
          when: (v) => v[name] === YES,
        },
      ]),
      START_DATE,
      { name: "endDate", label: "終了日", type: "date", width: "half" },
      { name: "complication", label: "合併症", maxLength: 500, width: "half" },
      { name: "contraindication", label: "禁忌・注意事項", maxLength: 500, width: "half" },
      { name: "goal", label: "治療方針・ゴール", type: "textarea", maxLength: 1000 },
      { name: "location", label: "実施場所", placeholder: "例：リハビリ室、ベッドサイド", width: "half" },
      { name: "planEvaluatedOn", label: "計画評価の実施日", type: "date", width: "half" },
      // 外来の加算は、会計依頼で入力する（BR-105）
      ...(isInpatient ? ADDITION_FIELDS : []),
      NOTE,
    ],
    values: (content, { source }) => {
      const { rehabilitation: v, acutePeriods } = content as Content<"RehabilitationContent">;
      const periods = acutePeriods.map(({ state, startedOn, endedOn, isSuspected }) => ({
        state,
        startedOn,
        endedOn: endedOn ?? "",
        isSuspected: check(isSuspected),
      }));
      return {
        category: v.diseaseCategory,
        disease: String(v.patientDiseaseId),
        startReason: v.startReason,
        countedFrom: v.startDateForLimit,
        pt: check(v.hasPt),
        ot: check(v.hasOt),
        st: check(v.hasSt),
        ptContent: v.ptContent ?? "",
        otContent: v.otContent ?? "",
        stContent: v.stContent ?? "",
        endDate: source?.order.endDate ?? "",
        complication: v.complication ?? "",
        contraindication: v.contraindication ?? "",
        goal: v.goal ?? "",
        location: v.location ?? "",
        planEvaluatedOn: v.planEvaluatedOn ?? "",
        additionTarget: v.additionTarget ?? "",
        additionStartReason: v.additionStartReason ?? "",
        additionStartDate: v.additionStartDate ?? "",
        earlyAdditionAdmissionDate: v.earlyAdditionAdmissionDate ?? "",
        acutePeriods: periods.length > 0 ? JSON.stringify(periods) : "",
      };
    },
    validate: ({ pt, ot, st }) => ({
      pt: !pt && !ot && !st ? "療法を一つ以上選んでください。" : undefined,
    }),
    input: (v, { source }) => {
      const old = source?.content.__typename === "RehabilitationContent" ? source.content.rehabilitation : null;
      const periods: FormValues[] = v.acutePeriods ? JSON.parse(v.acutePeriods) : [];
      return {
        diseaseCategory: v.category as "運動器",
        patientDiseaseId: Number(v.disease),
        startReason: v.startReason as "発症日",
        startDateForLimit: v.countedFrom,
        hasPt: v.pt === YES,
        hasOt: v.ot === YES,
        hasSt: v.st === YES,
        ptContent: text(v.ptContent),
        otContent: text(v.otContent),
        stContent: text(v.stContent),
        endDate: text(v.endDate),
        complication: text(v.complication),
        contraindication: text(v.contraindication),
        goal: text(v.goal),
        location: text(v.location),
        planEvaluatedOn: text(v.planEvaluatedOn),
        additionTarget: text(v.additionTarget) as "対象" | null,
        additionStartReason: text(v.additionStartReason) as "発症日" | null,
        additionStartDate: text(v.additionStartDate),
        earlyAdditionAdmissionDate: text(v.earlyAdditionAdmissionDate),
        acutePeriods: periods.map(({ state, startedOn, endedOn, isSuspected }) => ({
          state: state as "ア",
          startedOn,
          endedOn: isSuspected === YES ? null : text(endedOn),
          isSuspected: isSuspected === YES,
        })),
        previousAdmissionDate: old?.previousAdmissionDate,
        isTransferredIn: old?.isTransferredIn,
      };
    },
  },

  食事: {
    fields: ({ masters }) => {
      const item = (name: string, category: string): FormField => ({
        name,
        label: category,
        type: "select",
        options: (masters?.mealItems ?? []).filter((m) => m.category === category).map(toChoice),
        width: "half",
      });
      return [
        START_DATE,
        { name: "startTiming", label: "どの食事から", type: "select", options: MEALS, required: true, width: "half" },
        { name: "endDate", label: "終了日", type: "date", width: "half" },
        {
          name: "endTiming",
          label: "どの食事まで",
          type: "select",
          options: MEALS,
          required: true,
          width: "half",
          when: (v) => !!v.endDate,
        },
        item("diet", "治療食"),
        {
          name: "specialDietKind",
          label: "特別食加算",
          type: "select",
          options: ["治療食", "要嚥下調整食"],
          width: "half",
        },
        {
          name: "specialDietDisease",
          label: "加算の根拠になる傷病名",
          type: "select",
          options: diseaseChoices(masters),
          required: true,
          when: (v) => !!v.specialDietKind,
        },
        item("staple", "主食"),
        item("side", "副食"),
        item("tube", "経管食"),
        item("drink", "飲料"),
        { name: "isOnlyTubeProduct", label: "市販の流動食だけを使う", type: "check", when: (v) => !!v.tube },
        { name: "caution", label: "注意事項", maxLength: 500 },
      ];
    },
    values: (content, { masters, source }) => {
      const { meal: v } = content as Content<"MealContent">;
      const disease = masters?.patientDiseases?.find(({ disease }) => disease.displayName === v.specialDietDisease);
      return {
        startTiming: v.startTiming,
        endDate: source?.order.endDate ?? "",
        endTiming: v.endTiming ?? "",
        diet: show(v.dietItemId),
        specialDietKind: v.specialDietKind ?? "",
        specialDietDisease: show(disease?.disease.id ?? null),
        staple: show(v.stapleItemId),
        side: show(v.sideItemId),
        tube: show(v.tubeItemId),
        drink: show(v.drinkItemId),
        isOnlyTubeProduct: check(v.isOnlyTubeProduct),
        caution: v.caution ?? "",
      };
    },
    input: (v) => ({
      startTiming: v.startTiming as "朝",
      endDate: text(v.endDate),
      endTiming: v.endDate ? (v.endTiming as "朝") : null,
      dietItemId: number(v.diet),
      specialDietKind: text(v.specialDietKind) as "治療食" | null,
      specialDietDiseaseId: number(v.specialDietDisease),
      isOnlyTubeProduct: v.isOnlyTubeProduct === YES,
      stapleItemId: number(v.staple),
      sideItemId: number(v.side),
      tubeItemId: number(v.tube),
      drinkItemId: number(v.drink),
      caution: text(v.caution),
    }),
  },

  会計依頼: {
    description: "すでに行ったことだけを登録します。",
    fields: ({ on, isInpatient }) => [
      {
        name: "items",
        label: "項目",
        type: "custom",
        required: true,
        render: ({ id, value, invalid, onChange }) => (
          <PickedItems
            value={value}
            quantityLabel="数量"
            noteLabel="補足"
            search={(add) => (
              <AccountingItemSearch
                id={id}
                on={on}
                setting={settingOf(isInpatient)}
                hasSections
                invalid={invalid}
                onSelect={({ key, name, unit }) => add({ key, name, unit, quantity: "1" })}
              />
            )}
            more={(item, edit) => {
              const sectionCode = idIn(item.key, "section");
              return (
                sectionCode && (
                  <SectionValues
                    item={item}
                    sectionCode={sectionCode}
                    on={on}
                    setting={settingOf(isInpatient)}
                    hint="分からない値は空けておけます。会計のときに決めます。"
                    onChange={(values) => edit({ values })}
                  />
                )
              );
            }}
            onChange={onChange}
          />
        ),
      },
      { ...START_DATE, label: "実施日" },
    ],
    values: (content) => ({
      items: JSON.stringify([
        ...(content as Content<"AccountingRequestContent">).requests.map(({ code, name, item }) => ({
          key: item.facilityMedicineId
            ? `medicine:${item.facilityMedicineId}`
            : item.nonInsuredServiceId
              ? `service:${item.nonInsuredServiceId}`
              : `${item.equipmentMasterId ? "equipment" : "procedure"}:${code}`,
          name,
          quantity: plain(item.quantity),
          note: item.note ?? "",
          minutes: item.minutes?.toString(),
        })),
        ...(content as Content<"AccountingRequestContent">).undecided.map((choice) => ({
          key: `section:${choice.sectionCode}`,
          name: choice.name,
          quantity: plain(choice.quantity),
          note: choice.note ?? "",
          values: parseValues(choice.choiceValues),
        })),
      ]),
    }),
    validate: ({ items }) => ({
      items: hasError(parsePicked(items)) ? "数量を入れてください。" : undefined,
    }),
    input: ({ items }) => ({
      items: parsePicked(items).map(({ key, quantity, note, values, minutes }) => ({
        procedureCode: idIn(key, "procedure"),
        sectionCode: idIn(key, "section"),
        values: Object.entries(values ?? {}).flatMap(([name, value]) => (value ? [{ name, value }] : [])),
        facilityMedicineId: number(idIn(key, "medicine") ?? ""),
        equipmentCode: idIn(key, "equipment"),
        nonInsuredServiceId: number(idIn(key, "service") ?? ""),
        quantity,
        minutes: number(minutes ?? ""),
        note: text(note),
      })),
    }),
  },

  輸血: {
    description: "登録すると、二人での照合と、開始後の観察を手配するよう知らせます。",
    fields: ({ masters }) => [
      {
        name: "product",
        label: "血液製剤",
        type: "select",
        options: (masters?.facilityMedicines ?? [])
          .map(({ facilityMedicine }) => facilityMedicine)
          .filter((m) => m.bloodKind)
          .map(toChoice),
        required: true,
        width: "half",
      },
      { name: "units", label: "単位数", type: "number", unit: "単位", required: true, width: "half" },
      { ...START_DATE, label: "予定日" },
      { name: "time", label: "予定時刻", type: "time", required: true, width: "half" },
      { name: "isBloodTypeConfirmed", label: "血液型が確定していることを確かめた", type: "check" },
      {
        name: "consentFile",
        label: "保存した同意書",
        type: "select",
        options: (masters?.transfusionReadiness?.consentFiles ?? []).map(({ id, title }) => ({
          value: String(id),
          label: title,
        })),
      },
      { name: "isEmergency", label: "緊急", type: "check", width: "half" },
      { name: "emergencyReason", label: "緊急の理由", required: true, when: (v) => v.isEmergency === YES },
    ],
    values: (content) => {
      const { transfusion: v } = content as Content<"TransfusionContent">;
      return {
        product: show(v.facilityMedicineId),
        units: String(v.units),
        time: v.scheduledTime ?? "",
        isBloodTypeConfirmed: check(v.bloodTypeConfirmed),
        consentFile: show(v.consentFileId),
        isEmergency: check(v.emergencyReason !== null),
        emergencyReason: v.emergencyReason ?? "",
      };
    },
    input: (v) => ({
      facilityMedicineId: Number(v.product),
      units: Number(v.units),
      scheduledTime: v.time,
      isBloodTypeConfirmed: v.isBloodTypeConfirmed === YES,
      consentFileId: number(v.consentFile),
      emergencyReason: v.isEmergency === YES ? v.emergencyReason : null,
    }),
  },
};

/** 伝票の区切り。人が考える順に並べ、どの項目をどこに置くかを決める */
export const ORDER_PARTS: { [Kind in FormOrderKind]: { parts: readonly string[]; of: Record<string, string> } } = {
  注射: {
    parts: ["何を", "どうやって", "いつ", "備考"],
    of: {
      isDone: "いつ",
      performedAt: "いつ",
      unverifiedReason: "いつ",
      startDate: "いつ",
      days: "いつ",
      items: "何を",
      technique: "どうやって",
      infusionRate: "どうやって",
      timings: "いつ",
      intervalDays: "いつ",
      note: "備考",
    },
  },
  検体検査: { parts: ["いつ", "何を調べる"], of: { startDate: "いつ", isUrgent: "いつ", tests: "何を調べる" } },
  生体検査: { parts: ["何を調べる", "いつ"], of: { startDate: "いつ", undecided: "いつ", items: "何を調べる" } },
  照射: {
    parts: ["何で", "どこを、どう撮る", "造影", "いつ", "補足"],
    of: {
      startDate: "いつ",
      device: "何で",
      part: "どこを、どう撮る",
      directions: "どこを、どう撮る",
      condition: "どこを、どう撮る",
      side: "どこを、どう撮る",
      imageCount: "どこを、どう撮る",
      contrastMethod: "造影",
      contrast: "造影",
      supplement: "補足",
    },
  },
  リハビリ: {
    parts: ["何のために", "何を", "いつ、どこで", "気をつけること", "加算", "備考"],
    of: {
      category: "何のために",
      disease: "何のために",
      startReason: "何のために",
      countedFrom: "何のために",
      goal: "何のために",
      pt: "何を",
      ot: "何を",
      st: "何を",
      ptContent: "何を",
      otContent: "何を",
      stContent: "何を",
      startDate: "いつ、どこで",
      endDate: "いつ、どこで",
      location: "いつ、どこで",
      planEvaluatedOn: "いつ、どこで",
      complication: "気をつけること",
      contraindication: "気をつけること",
      additionTarget: "加算",
      earlyAdditionAdmissionDate: "加算",
      additionStartReason: "加算",
      additionStartDate: "加算",
      acutePeriods: "加算",
      note: "備考",
    },
  },
  食事: {
    parts: ["いつ", "何を", "特別食", "注意事項"],
    of: {
      startDate: "いつ",
      startTiming: "いつ",
      endDate: "いつ",
      endTiming: "いつ",
      diet: "特別食",
      specialDietKind: "特別食",
      specialDietDisease: "特別食",
      staple: "何を",
      side: "何を",
      tube: "何を",
      drink: "何を",
      isOnlyTubeProduct: "何を",
      caution: "注意事項",
    },
  },
  会計依頼: { parts: ["何を", "いつ"], of: { items: "何を", startDate: "いつ" } },
  輸血: {
    parts: ["何を", "いつ", "確かめたこと", "緊急のとき"],
    of: {
      product: "何を",
      units: "何を",
      startDate: "いつ",
      time: "いつ",
      isBloodTypeConfirmed: "確かめたこと",
      consentFile: "確かめたこと",
      isEmergency: "緊急のとき",
      emergencyReason: "緊急のとき",
    },
  },
};

/** 項目に、伝票の区切りを付ける。決めていない項目があれば、最後の区切りに入れて隠さない */
export const withParts = (kind: FormOrderKind, fields: FormField[]): FormField[] =>
  fields.map((field) => ({ ...field, part: ORDER_PARTS[kind].of[field.name] ?? ORDER_PARTS[kind].parts.at(-1) }));

const THERAPIES = [
  { name: "pt", label: "理学療法", placeholder: "例：関節可動域訓練、筋力増強訓練" },
  { name: "ot", label: "作業療法", placeholder: "例：着替えと入浴の練習" },
  { name: "st", label: "言語聴覚療法", placeholder: "例：飲み込みの練習" },
];

const diseaseChoices = (masters: OrderMastersQuery | undefined): Choice[] =>
  (masters?.patientDiseases ?? [])
    .filter(({ disease }) => !disease.endDate)
    .map(({ disease }) => ({ value: String(disease.id), label: disease.displayName }));

function imageCountOf({ directions, side }: FormValues) {
  const count = directions ? directions.split(SEPARATOR).length : 0;
  return count > 0 ? String(count * (side === "両側" ? 2 : 1)) : "";
}

/** 検査項目を、マスターの分類で並べる */
function groupTests(tests: OrderMastersQuery["labTests"]) {
  const groupOf = (test: (typeof tests)[number]) => test.resultCategory ?? "";
  const groups = [...new Set(tests.map(groupOf))].map((label) => ({
    label,
    options: tests.filter((test) => groupOf(test) === label).map(toChoice),
  }));
  return { groups, options: groups.flatMap(({ options }) => options) };
}

/** 期間と加算は、複製しても写さずに入れ直す */
const NOT_COPIED = {
  undecided: "",
  endDate: "",
  endTiming: "",
  additionTarget: "",
  additionStartReason: "",
  additionStartDate: "",
  earlyAdditionAdmissionDate: "",
  acutePeriods: "",
};

/** 入力の初期値 */
export function initialValues(kind: FormOrderKind, context: OrderFormContext): FormValues {
  const form = ORDER_FORMS[kind];
  const { on, now, source, isChange } = context;
  const blank = { ...form.initial, startDate: on, performedAt: toLocal(now) };
  if (!source) return blank;
  const { startDate, note } = source.order;
  const values = { ...form.values(source.content, context), note: note ?? "" };
  return isChange
    ? { ...values, startDate: startDate ?? on, undecided: check(startDate === null) }
    : { ...blank, ...values, ...NOT_COPIED };
}
