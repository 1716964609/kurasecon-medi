import type { AreaId, Article } from "../types";
import { ACCIDENT } from "./accident";
import { BILLING } from "./billing";
import { CLAIM } from "./claim";
import { CONSULTATION } from "./consultation";
import { DEPARTMENT } from "./department";
import { LANGUAGE } from "./language";
import { ORDER } from "./order";
import { RECEPTION } from "./reception";
import { SETTING } from "./setting";
import { STANDARD } from "./standard";
import { START } from "./start";
import { WARD } from "./ward";

export const ARTICLES_BY_AREA: Record<AreaId, Article[]> = {
  start: START,
  reception: RECEPTION,
  consultation: CONSULTATION,
  order: ORDER,
  department: DEPARTMENT,
  ward: WARD,
  billing: BILLING,
  claim: CLAIM,
  accident: ACCIDENT,
  language: LANGUAGE,
  standard: STANDARD,
  setting: SETTING,
};
