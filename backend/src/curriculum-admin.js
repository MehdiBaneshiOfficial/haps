"use strict";

const $ = id => document.getElementById(id);
const csrf = document.querySelector('meta[name="csrf-token"]').content;
const levels = [
  ["پایه", "grades"], ["رشته", "tracks"], ["درس", "books"], ["فصل", "chapters"], ["زیرمبحث", "topics"],
];
const errors = {
  login_required: "نشست منقضی شده. دوباره وارد شوید.",
  bad_csrf: "نشست تغییر کرده. صفحه را دوباره باز کنید.",
  newer_revision: "نسخهٔ جدیدتری منتشر شده. پیش از بازخوانی، تغییرات این صفحه را بررسی کنید.",
  duplicate_item: "در یک سطح، مورد تکراری وجود دارد.",
  invalid_name: "نام یکی از موارد معتبر نیست.",
  catalog_too_large: "حجم بانک از حد مجاز بیشتر است.",
};
let catalog;
let selection = Array(levels.length).fill(-1);
let dirty = false;
let busy = false;
let editing;

function mark(message, error = false) {
  $("status").textContent = message;
  $("status").classList.toggle("danger", error);
  $("publish").disabled = !catalog || !dirty || busy;
}

function button(label, action, className = "") {
  const element = document.createElement("button");
  element.type = "button";
  element.className = className;
  element.textContent = label;
  element.addEventListener("click", action);
  return element;
}

function itemsAt(level) {
  if (!catalog) return null;
  let parent = catalog;
  for (let i = 0; i < level && parent; i++) parent = parent[levels[i][1]][selection[i]];
  return parent ? parent[levels[level][1]] : null;
}

function displayName(value) {
  return typeof value === "string" ? value : value.name;
}

function select(level, index) {
  selection[level] = index;
  selection.fill(-1, level + 1);
  render();
}

function render() {
  const root = $("levels");
  root.replaceChildren();
  levels.forEach(([label], level) => {
    const items = itemsAt(level);
    const chosen = items?.[selection[level]];
    const section = document.createElement("section");
    section.className = "card";
    const title = document.createElement("h2");
    title.textContent = label;
    const actions = document.createElement("div");
    actions.className = "actions";
    const add = button("افزودن", () => openEditor(level, -1));
    const edit = button("ویرایش", () => openEditor(level, selection[level]));
    const remove = button("حذف", () => {
      if (!confirm("«" + displayName(chosen) + "» حذف شود؟ زیرمجموعه‌های آن هم حذف می‌شوند.")) return;
      items.splice(selection[level], 1);
      dirty = true;
      select(level, -1);
      mark("تغییرات هنوز منتشر نشده‌اند.");
    }, "danger");
    add.disabled = !items || busy;
    edit.disabled = chosen === undefined || busy;
    remove.disabled = chosen === undefined || busy;
    actions.append(add, edit, remove);
    const list = document.createElement("div");
    list.className = "items";
    (items || []).forEach((item, index) => {
      const row = button(displayName(item), () => select(level, index));
      row.setAttribute("aria-pressed", index === selection[level] ? "true" : "false");
      list.append(row);
    });
    if (!items?.length) {
      const empty = document.createElement("p");
      empty.className = "empty";
      empty.textContent = items ? "هنوز موردی ثبت نشده." : "ابتدا مورد بالادست را انتخاب کنید.";
      list.append(empty);
    }
    section.append(title, actions, list);
    root.append(section);
  });
}

function openEditor(level, index) {
  const items = itemsAt(level);
  if (!items) return;
  editing = { level, index, items };
  $("editor-title").textContent = (index < 0 ? "افزودن " : "ویرایش ") + levels[level][0];
  const newGrade = level === 0 && index < 0;
  $("grade-number").hidden = !newGrade;
  $("item-number").required = newGrade;
  $("item-number").value = "";
  $("item-name").value = index >= 0 ? displayName(items[index]) : "";
  $("editor-error").textContent = "";
  $("editor").showModal();
  $(newGrade ? "item-number" : "item-name").focus();
}

function newId(prefix) {
  const bytes = crypto.getRandomValues(new Uint8Array(8));
  return prefix + Array.from(bytes, n => n.toString(16).padStart(2, "0")).join("");
}

$("editor-form").addEventListener("submit", event => {
  event.preventDefault();
  const { level, index, items } = editing;
  const name = $("item-name").value.trim();
  if (!name) return;
  if (items.some((item, pos) => pos !== index && displayName(item) === name)) {
    $("editor-error").textContent = "این نام در همین فهرست وجود دارد.";
    return;
  }
  if (index >= 0) {
    if (level === 4) items[index] = name;
    else items[index].name = name;
  } else if (level === 0) {
    const id = $("item-number").valueAsNumber;
    if (!Number.isInteger(id) || id < 1 || id > 99 || items.some(grade => grade.id === id)) {
      $("editor-error").textContent = "شمارهٔ پایه را از ۱ تا ۹۹ و بدون تکرار وارد کنید.";
      return;
    }
    items.push({ id, name, tracks: [] });
  } else if (level === 1) {
    items.push({ id: newId("trk_"), name, books: [] });
  } else if (level === 2) {
    items.push({ id: newId("book_"), name, chapters: [] });
  } else if (level === 3) {
    items.push({ name, topics: [] });
  } else {
    items.push(name);
  }
  dirty = true;
  $("editor").close();
  select(level, index < 0 ? items.length - 1 : index);
  mark("تغییرات هنوز منتشر نشده‌اند.");
});
$("cancel").addEventListener("click", () => $("editor").close());

async function fetchCatalog(url, options) {
  const response = await fetch(url, options);
  const data = await response.json();
  if (!response.ok) throw new Error(errors[data.error] || "عملیات انجام نشد. دوباره تلاش کنید.");
  return data;
}

async function load() {
  if (busy || (dirty && !confirm("تغییرات منتشرنشده کنار گذاشته شوند؟"))) return;
  busy = true;
  mark("در حال بارگیری…");
  try {
    catalog = await fetchCatalog("?data=1");
    selection = Array(levels.length).fill(-1);
    dirty = false;
    busy = false;
    mark("نسخهٔ منتشرشده " + catalog.revision.toLocaleString("fa"));
  } catch (error) {
    busy = false;
    mark(error.message, true);
  }
  render();
}

async function publish() {
  if (busy || !catalog || !dirty) return;
  busy = true;
  render();
  mark("در حال انتشار…");
  try {
    catalog = await fetchCatalog(location.pathname, {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-CSRF-Token": csrf },
      body: JSON.stringify(catalog),
    });
    selection = Array(levels.length).fill(-1);
    dirty = false;
    busy = false;
    mark("نسخهٔ " + catalog.revision.toLocaleString("fa") + " برای اپ منتشر شد.");
  } catch (error) {
    busy = false;
    mark(error.message, true);
  }
  render();
}

$("reload").addEventListener("click", load);
$("publish").addEventListener("click", publish);
window.addEventListener("beforeunload", event => {
  if (dirty) { event.preventDefault(); event.returnValue = ""; }
});
load();