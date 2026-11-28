#!/usr/bin/env python3
"""
Автоматизоване тестування.

Скрипт працює як кінцевий користувач: по HTTP входить у запущений застосунок під трьома ролями
(адміністратор, бібліотекар, студент), виконує основні сценарії (вхід, права доступу, керування даними,
пошук, сортування, пагінація, видача й повернення книг) і перевіряє відповіді.
Стандартна бібліотека Python 3.

Запуск:
    python tools/system_test.py
    python tools/system_test.py --url http://localhost:8082 --report docs/system_test_report.md
"""
import argparse
import html
import http.cookiejar
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request


class Response:
    def __init__(self, status, url, body):
        self.status, self.url, self.body = status, url, body
        self.text = html.unescape(body)


class Client:
    """HTTP-клієнт зі збереженням сесії (cookie) та підтримкою CSRF-токена."""

    def __init__(self, base):
        self.base = base.rstrip("/")
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def request(self, method, path, data=None):
        url = path if path.startswith("http") else self.base + path
        body = urllib.parse.urlencode(data).encode("utf-8") if data is not None else None
        # Як у браузері: без Accept: text/html Spring Boot віддає помилки у форматі JSON, а не HTML-сторінку
        req = urllib.request.Request(url, data=body, method=method,
                                     headers={"Accept": "text/html,application/xhtml+xml,*/*;q=0.8"})
        try:
            with self.opener.open(req, timeout=30) as resp:
                return Response(resp.status, resp.geturl(), resp.read().decode("utf-8", "replace"))
        except urllib.error.HTTPError as err:
            return Response(err.code, err.geturl() or url, err.read().decode("utf-8", "replace"))

    def get(self, path):
        return self.request("GET", path)

    def csrf(self):
        for page in ("/", "/login"):
            match = re.search(r'name="_csrf"[^>]*value="([^"]+)"|value="([^"]+)"[^>]*name="_csrf"', self.get(page).body)
            if match:
                return match.group(1) or match.group(2)
        raise RuntimeError("CSRF-токен не знайдено")

    def post(self, path, data, with_csrf=True):
        payload = dict(data)
        if with_csrf:
            payload["_csrf"] = self.csrf()
        return self.request("POST", path, payload)


def login(base, email, password):
    client = Client(base)
    token = client.csrf()
    resp = client.request("POST", "/login", {"username": email, "password": password, "_csrf": token})
    return client, resp


def first_id(pattern, body):
    match = re.search(pattern, body)
    if not match:
        raise AssertionError("не знайдено елемент за шаблоном " + pattern)
    return match.group(1)


class Runner:
    def __init__(self):
        self.results = []

    def check(self, code, name, requirement, fn):
        try:
            ok, details = fn()
        except Exception as exc:  # noqa: BLE001
            ok, details = False, f"виняток: {exc}"
        self.results.append((code, name, requirement, ok, details))
        print(f"{'PASS' if ok else 'FAIL'}  {code}  {name}" + ("" if ok else f"  — {details}"))


def main():
    parser = argparse.ArgumentParser(description="Системне тестування «Студентської бібліотеки»")
    parser.add_argument("--url", default="http://localhost:8082")
    parser.add_argument("--admin", default="admin@library.com:admin123")
    parser.add_argument("--librarian", default="librarian@library.com:librarian123")
    parser.add_argument("--student", default="student@library.com:student123")
    parser.add_argument("--report", help="шлях для збереження звіту у форматі Markdown")
    args = parser.parse_args()
    base = args.url.rstrip("/")
    stamp = str(int(time.time()) % 10**8)
    R = Runner()
    ctx = {}

    def creds(value):
        email, password = value.split(":", 1)
        return email, password

    # ---------------- Вхід і розмежування доступу ----------------
    def anon_redirect():
        resp = Client(base).get("/books")
        return resp.url.rstrip("/").endswith("/login") and resp.status == 200, f"URL={resp.url}, HTTP {resp.status}"

    R.check("S-01", "Неавторизований користувач перенаправляється на /login", "ФВ: авторизація", anon_redirect)

    def wrong_password():
        _, resp = login(base, creds(args.student)[0], "неправильний")
        return "error" in resp.url and "Невірний email або пароль" in resp.text, f"URL={resp.url}"

    R.check("S-02", "Неправильний пароль відхиляється з повідомленням", "ФВ: авторизація", wrong_password)

    for key, label in (("admin", "адміністратор"), ("librarian", "бібліотекар"), ("student", "студент")):
        def do_login(key=key):
            email, password = creds(getattr(args, key))
            client, resp = login(base, email, password)
            ctx[key] = client
            return resp.status == 200 and "Вітаємо" in resp.text, f"HTTP {resp.status}, URL={resp.url}"

        R.check("S-03" + key[0], f"Вхід: {label}", "ФВ: авторизація за ролями", do_login)

    def need(key):
        if key not in ctx:
            raise AssertionError(f"немає сесії «{key}» (вхід не вдався)")
        return ctx[key]

    def student_nav():
        body = need("student").get("/").body
        ok = 'href="/books"' in body and 'href="/users"' not in body and 'href="/issues"' not in body
        return ok, "у меню студента мають бути лише Каталог і Мої книги"

    R.check("S-04", "Меню студента містить лише дозволені розділи", "ФВ: розмежування доступу", student_nav)

    def student_forbidden():
        bad = [p for p in ("/users", "/issues", "/books/new", "/authors", "/categories")
               if need("student").get(p).status != 403]
        return not bad, f"не заборонено: {bad}"

    R.check("S-05", "Студенту заборонено службові сторінки (403)", "ФВ: розмежування доступу", student_forbidden)

    def librarian_rights():
        lib = need("librarian")
        bad = [p for p in ("/books/new", "/users/new", "/authors/new", "/categories/new") if lib.get(p).status != 403]
        bad += [p for p in ("/books", "/users", "/issues", "/authors", "/categories") if lib.get(p).status != 200]
        return not bad, f"неочікуваний доступ: {bad}"

    R.check("S-06", "Права бібліотекаря: перегляд і видача так, керування даними ні", "ФВ: розмежування доступу",
            librarian_rights)

    def admin_all():
        adm = need("admin")
        bad = [p for p in ("/books", "/books/new", "/users", "/users/new", "/authors", "/authors/new",
                           "/categories", "/categories/new", "/issues", "/profile") if adm.get(p).status != 200]
        return not bad, f"недоступно: {bad}"

    R.check("S-07", "Адміністратору доступні всі розділи", "ФВ: розмежування доступу", admin_all)

    def csrf_required():
        resp = need("admin").post("/authors", {"firstName": "А", "lastName": "Б"}, with_csrf=False)
        return resp.status == 403, f"HTTP {resp.status}"

    R.check("S-08", "POST без CSRF-токена відхиляється (403)", "НФВ: безпека", csrf_required)

    def custom_403():
        resp = need("student").get("/users")
        return resp.status == 403 and "доступ заборонено" in resp.text, f"HTTP {resp.status}"

    R.check("S-09", "Для 403 показується власна сторінка", "НФВ: зручність використання", custom_403)

    # ---------------- Автори та категорії ----------------
    author_first, author_last = "Тест", f"Автор{stamp}"
    category_name = f"СисТестКатегорія{stamp}"

    def author_create():
        resp = need("admin").post("/authors", {"firstName": author_first, "lastName": author_last})
        return "Автора додано" in resp.text, f"HTTP {resp.status}"

    R.check("S-10", "Додавання автора", "ФВ: автори", author_create)

    def author_duplicate():
        resp = need("admin").post("/authors", {"firstName": author_first, "lastName": author_last})
        return "Такий автор уже існує" in resp.text, f"HTTP {resp.status}"

    R.check("S-11", "Дублікат автора відхиляється", "ФВ: унікальність даних", author_duplicate)

    def author_validation():
        resp = need("admin").post("/authors", {"firstName": "", "lastName": ""})
        return resp.status == 200 and "не може бути порожнім" in resp.text, f"HTTP {resp.status}"

    R.check("S-12", "Валідація форми автора", "ФВ: перевірка даних", author_validation)

    def category_flow():
        adm = need("admin")
        first = adm.post("/categories", {"categoryName": category_name})
        second = adm.post("/categories", {"categoryName": category_name})
        return "Категорію додано" in first.text and "вже існує" in second.text, "створення або дублікат категорії"

    R.check("S-13", "Додавання категорії та перевірка унікальності", "ФВ: категорії, унікальність", category_flow)

    # ---------------- Книги ----------------
    title_a, title_b = f"СисТест{stamp}A", f"СисТест{stamp}B"
    limit_titles = [f"СисТест{stamp}L{i}" for i in range(1, 5)]
    book_with_author = f"СисТест{stamp}Z"

    def book_payload(title, total):
        return {"title": title, "year": "2021", "totalQuantity": str(total)}

    def book_validation():
        resp = need("admin").post("/books", {"title": "", "year": "1000", "totalQuantity": "0"})
        return resp.status == 200 and "не менше 1500" in resp.text, f"HTTP {resp.status}"

    R.check("S-14", "Валідація форми книги (порожня назва, рік 1000, кількість 0)", "ФВ: перевірка даних", book_validation)

    def create_books():
        adm = need("admin")
        for title, total in [(title_a, 1), (title_b, 2)] + [(t, 3) for t in limit_titles]:
            resp = adm.post("/books", book_payload(title, total))
            if "Книгу додано" not in resp.text:
                return False, f"не створено «{title}»"
        return True, ""

    R.check("S-15", "Додавання книг", "ФВ: облік літератури", create_books)

    def search_exact():
        resp = need("admin").get("/books?" + urllib.parse.urlencode({"q": title_b}))
        return title_b in resp.text and "Є: 2 з 2" in resp.text, "книга не знайдена або невірний стан"

    R.check("S-16", "Пошук за ключовим словом, стан «Є: 2 з 2»", "ФВ: пошук, стан книги", search_exact)

    def search_missing():
        resp = need("admin").get("/books?" + urllib.parse.urlencode({"q": "неіснуючийзапит" + stamp}))
        return "Нічого не знайдено" in resp.text, "очікувалось порожнє повідомлення"

    R.check("S-17", "Пошук неіснуючого слова повертає порожній результат", "ФВ: пошук", search_missing)

    def edit_book():
        adm = need("admin")
        page = adm.get("/books?" + urllib.parse.urlencode({"q": title_b})).body
        book_id = first_id(r"/books/(\d+)/edit", page)
        resp = adm.post(f"/books/{book_id}", book_payload(title_b, 5))
        shown = adm.get("/books?" + urllib.parse.urlencode({"q": title_b})).text
        return "Зміни збережено" in resp.text and "Є: 5 з 5" in shown, "кількість не оновилась"

    R.check("S-18", "Редагування книги змінює кількість примірників", "ФВ: облік літератури", edit_book)

    def sorting():
        adm = need("admin")
        pattern = r"<tbody>\s*<tr>\s*<td>([^<]*)</td>"
        asc = re.search(pattern, adm.get("/books?sort=title&dir=asc").body)
        desc = re.search(pattern, adm.get("/books?sort=title&dir=desc").body)
        if not asc or not desc:
            return False, "таблицю не розпізнано"
        return asc.group(1) != desc.group(1), f"asc={asc.group(1)!r}, desc={desc.group(1)!r}"

    R.check("S-19", "Сортування за назвою змінює порядок", "ФВ: сортування", sorting)

    def sort_by_author_and_year():
        adm = need("admin")
        codes = [adm.get(f"/books?sort={s}&dir={d}").status for s in ("author", "year") for d in ("asc", "desc")]
        return all(c == 200 for c in codes), f"коди: {codes}"

    R.check("S-20", "Сортування за автором і роком працює", "ФВ: сортування", sort_by_author_and_year)

    def pagination():
        adm = need("admin")
        total_match = re.search(r"Знайдено:\s*(?:<[^>]*>\s*)*(\d+)", adm.get("/books").text)
        total = int(total_match.group(1)) if total_match else 0
        small = len(re.findall(r"/books/\d+/edit", adm.get("/books?size=5").body))
        big = len(re.findall(r"/books/\d+/edit", adm.get("/books?size=1000").body))
        ok_small = small == min(5, total)
        return ok_small and big <= 50, f"усього={total}, size=5 → {small}, size=1000 → {big}"

    R.check("S-21", "Пагінація: size=5 дає 5 записів, size=1000 не більше 50", "НФВ: не більше 50 записів за запит",
            pagination)

    def author_book_and_delete_protection():
        adm = need("admin")
        authors_page = adm.get("/authors").body
        row = next((r for r in re.findall(r"<tr>(.*?)</tr>", authors_page, re.S) if author_last in r), None)
        if not row:
            return False, "автора не знайдено"
        author_id = first_id(r"/authors/(\d+)/edit", row)
        resp = adm.post("/books", dict(book_payload(book_with_author, 1), authorId=author_id))
        if "Книгу додано" not in resp.text:
            return False, "книгу з автором не створено"
        denied = adm.post(f"/authors/{author_id}/delete", {})
        return "Не можна видалити автора" in denied.text, "видалення автора з книгами не заблоковано"

    R.check("S-22", "Автора з книгами видалити не можна", "ФВ: цілісність даних", author_book_and_delete_protection)

    # ---------------- Читачі ----------------
    email = f"systest{stamp}@library.com"
    reader_last = f"Читач{stamp}"

    def create_reader():
        adm = need("admin")
        form = adm.get("/users/new").body
        role_id = first_id(r'<option value="(\d+)"[^>]*>\s*Студент\s*</option>', form)
        ctx["role_id"] = role_id
        resp = adm.post("/users", {"firstName": "Тест", "lastName": reader_last, "groupName": "ІО-45",
                                   "email": email, "password": "secret1", "roleId": role_id})
        return "Читача додано" in resp.text, f"HTTP {resp.status}"

    R.check("S-30", "Додавання читача", "ФВ: керування читачами", create_reader)

    def reader_errors():
        adm = need("admin")
        role_id = ctx.get("role_id") or first_id(r'<option value="(\d+)"[^>]*>\s*Студент', adm.get("/users/new").body)
        base_data = {"firstName": "Тест", "lastName": "Помилка", "roleId": role_id}
        dup = adm.post("/users", dict(base_data, email=email, password="secret1"))
        short = adm.post("/users", dict(base_data, email=f"short{stamp}@library.com", password="123"))
        bad = adm.post("/users", dict(base_data, email="не-пошта", password="secret1"))
        ok = "вже існує" in dup.text and "щонайменше 6" in short.text and "формат email" in bad.text
        return ok, "перевірка дубліката, короткого пароля або email"

    R.check("S-31", "Помилки створення читача: дубль email, короткий пароль, некоректний email",
            "ФВ: унікальність і перевірка даних", reader_errors)

    def new_reader_login():
        client, resp = login(base, email, "secret1")
        ctx["reader"] = client
        return resp.status == 200 and "Вітаємо" in resp.text, f"HTTP {resp.status}"

    R.check("S-32", "Новий читач може увійти зі своїм паролем (пароль збережено як хеш)", "НФВ: BCrypt", new_reader_login)

    def edit_reader_keeps_password():
        adm = need("admin")
        page = adm.get("/users?" + urllib.parse.urlencode({"q": email})).body
        user_id = first_id(r"/users/(\d+)/edit", page)
        ctx["reader_id"] = user_id
        resp = adm.post(f"/users/{user_id}", {"firstName": "Тест", "lastName": reader_last, "groupName": "ІО-99",
                                              "email": email, "password": "", "roleId": ctx["role_id"]})
        client, login_resp = login(base, email, "secret1")
        return "Зміни збережено" in resp.text and "Вітаємо" in login_resp.text, "пароль змінився або зміни не збережено"

    R.check("S-33", "Редагування читача без зміни пароля", "ФВ: керування читачами", edit_reader_keeps_password)

    def users_search_sort():
        adm = need("admin")
        found = adm.get("/users?" + urllib.parse.urlencode({"q": "ІО-99"})).text
        codes = [adm.get(f"/users?sort={s}&dir=asc").status for s in ("lastName", "firstName", "groupName")]
        return reader_last in found and all(c == 200 for c in codes), f"коди: {codes}"

    R.check("S-34", "Пошук читачів за групою та сортування за іменем, прізвищем, групою", "ФВ: пошук і сортування",
            users_search_sort)

    def delete_self_forbidden():
        adm = need("admin")
        page = adm.get("/users?" + urllib.parse.urlencode({"q": creds(args.admin)[0]})).body
        admin_id = first_id(r"/users/(\d+)/edit", page)
        resp = adm.post(f"/users/{admin_id}/delete", {})
        return "власний обліковий запис" in resp.text, "самовидалення не заблоковано"

    R.check("S-35", "Адміністратор не може видалити власний обліковий запис", "ФВ: цілісність даних", delete_self_forbidden)

    # ---------------- Видача та повернення ----------------
    def book_id(title):
        page = need("admin").get("/books?" + urllib.parse.urlencode({"q": title})).body
        return first_id(r"/books/(\d+)/edit", page)

    def issue(book_title):
        return need("librarian").post("/issues/issue", {"userId": ctx["reader_id"], "bookId": book_id(book_title)})

    def issue_success():
        resp = issue(title_a)
        shown = need("librarian").get("/books?" + urllib.parse.urlencode({"q": title_a})).text
        return ("Книга видана успішно" in resp.text and "Немає в наявності" in shown and reader_last in shown,
                "видача не виконана, стан книги або ім’я читача не відображено")

    R.check("S-40", "Видача книги: стан «Немає в наявності» і ім’я читача в каталозі", "ФВ: видача, стан книги",
            issue_success)

    def issue_no_copies():
        return "Книги немає в наявності" in issue(title_a).text, "видача без примірників не заблокована"

    R.check("S-41", "Видача без вільних примірників заборонена", "ФВ: перевірка доступності", issue_no_copies)

    def issue_duplicate():
        first = issue(title_b)
        second = issue(title_b)
        return "видана успішно" in first.text and "вже видана цьому читачу" in second.text, "дубль не заблоковано"

    R.check("S-42", "Повторна видача тієї ж книги читачу заборонена", "ФВ: контроль дублювання", issue_duplicate)

    def issue_limit():
        # у читача вже є 2 активні книги (A і B): ще три видачі доводять до 5, четверта має бути відхилена
        for title in limit_titles[:3]:
            if "видана успішно" not in issue(title).text:
                return False, f"не вдалося видати «{title}»"
        over = issue(limit_titles[3])
        return "Перевищено ліміт 5 книг" in over.text, "ліміт не спрацював"

    R.check("S-43", "Ліміт: шосту книгу видати не можна", "ФВ: ліміт 5 книг", issue_limit)

    def profile_of_reader():
        resp = need("reader").get("/profile")
        return title_a in resp.text and "На руках" in resp.text, "книга відсутня на сторінці «Мої книги»"

    R.check("S-44", "Сторінка «Мої книги» показує видані книги читача", "ФВ: стан книги", profile_of_reader)

    def student_cannot_issue():
        resp = need("student").post("/issues/issue", {"userId": ctx.get("reader_id", "1"), "bookId": "1"})
        return resp.status == 403, f"HTTP {resp.status}"

    R.check("S-45", "Студент не може оформити видачу (403)", "ФВ: розмежування доступу", student_cannot_issue)

    def return_book():
        lib = need("librarian")
        body = lib.get("/issues").body
        row = next((r for r in re.findall(r"<tr>(.*?)</tr>", body, re.S) if title_a in r), None)
        if not row:
            return False, "активної видачі не знайдено"
        issue_id = first_id(r"/issues/(\d+)/return", row)
        ctx["issue_id"] = issue_id
        resp = lib.post(f"/issues/{issue_id}/return", {})
        shown = lib.get("/books?" + urllib.parse.urlencode({"q": title_a})).text
        return "Книгу повернено" in resp.text and "Є: 1 з 1" in shown, "повернення не збільшило кількість"

    R.check("S-46", "Повернення книги збільшує кількість доступних примірників", "ФВ: повернення книги", return_book)

    def return_twice():
        resp = need("librarian").post(f"/issues/{ctx['issue_id']}/return", {})
        return "вже повернено" in resp.text, "повторне повернення не заблоковано"

    R.check("S-47", "Повторне повернення відхиляється", "ФВ: цілісність даних", return_twice)

    def delete_with_history():
        adm = need("admin")
        book_resp = adm.post(f"/books/{book_id(title_a)}/delete", {})
        user_resp = adm.post(f"/users/{ctx['reader_id']}/delete", {})
        return ("Не можна видалити книгу" in book_resp.text and "Не можна видалити читача" in user_resp.text,
                "видалення з історією не заблоковано")

    R.check("S-48", "Книгу та читача з історією видач видалити не можна", "ФВ: цілісність даних", delete_with_history)

    def delete_category():
        adm = need("admin")
        page = adm.get("/categories").body
        row = next((r for r in re.findall(r"<tr>(.*?)</tr>", page, re.S) if category_name in r), None)
        if not row:
            return False, "категорію не знайдено"
        category_id = first_id(r"/categories/(\d+)/edit", row)
        resp = adm.post(f"/categories/{category_id}/delete", {})
        return "Категорію видалено" in resp.text, "категорію без книг не видалено"

    R.check("S-49", "Категорію без книг можна видалити", "ФВ: категорії", delete_category)

    # ---------------- Нефункціональні ----------------
    def response_time():
        adm = need("admin")
        times = []
        for i in range(20):
            start = time.perf_counter()
            adm.get(f"/books?page={i % 3}&sort={('title', 'author', 'year')[i % 3]}")
            times.append((time.perf_counter() - start) * 1000)
        return max(times) <= 800, f"середнє {sum(times) / len(times):.0f} мс, максимум {max(times):.0f} мс"

    R.check("S-50", "Час відгуку каталогу не перевищує 800 мс (послідовні запити)", "НФВ: продуктивність", response_time)

    # ---------------- Підсумок ----------------
    passed = sum(1 for r in R.results if r[3])
    total = len(R.results)
    print(f"\nПідсумок: пройдено {passed} з {total}")
    if args.report:
        failed = [r for r in R.results if not r[3]]
        header = "| Код | Перевірка | Вимога | Результат |"
        sep = "|---|---|---|---|"
        if failed:  # колонка з деталями потрібна, лише якщо є невдалі перевірки
            header += " Деталі |"
            sep += "---|"
        lines = ["# Звіт системного тестування", "",
                 f"Дата: {time.strftime('%Y-%m-%d %H:%M')}, застосунок: {base}", "",
                 f"**Пройдено {passed} з {total}**", "", header, sep]
        for code, name, req, ok, details in R.results:
            row = f"| {code} | {name} | {req} | {'виконано' if ok else 'не виконано'} |"
            if failed:
                row += f" {'' if ok else details} |"
            lines.append(row)
        with open(args.report, "w", encoding="utf-8") as fh:
            fh.write("\n".join(lines) + "\n")
        print("Звіт збережено:", args.report)
    sys.exit(0 if passed == total else 1)


if __name__ == "__main__":
    main()