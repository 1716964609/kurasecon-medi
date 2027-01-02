import { redirect } from "next/navigation";

/** 職種に合う初めの画面は、/home が選ぶ */
export const GET = () => redirect("/home");
