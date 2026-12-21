"""Reproduce the Bridge360 demo against an isolated, installed distribution."""
import argparse
from contextlib import contextmanager
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
from urllib.error import HTTPError
from urllib.request import Request, urlopen

LIB = Path(__file__).resolve().parents[1] / "build/install/bridge360/lib"
RECRUITER, ALPHA, BETA = 0, 1, 2


@contextmanager
def server(directory):
    java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"
    process = subprocess.Popen([java, "-cp", str(LIB / "*"), "bridge360.Bridge360Server"],
                               cwd=directory, env=dict(os.environ, BRIDGE360_PORT="0"),
                               stdout=subprocess.PIPE, text=True)
    try:
        url = process.stdout.readline().strip()
        match = re.fullmatch(r"(http://127\.0\.0\.1:[0-9]+)/(?:health|ui/)", url)
        if not match:
            raise RuntimeError("Сервис не запустился")
        yield match.group(1)
    finally:
        process.terminate()
        try:
            process.wait(timeout=8)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()


class Demo:
    def __init__(self, step, full=False):
        self.full = full
        self.step = step
        self.contents = []
        self.heading = ["# Bridge360 · Запросы и фактические ответы", "",
                         "Чистая база, два запуска сервиса. Время событий и ID при повторном прогоне могут отличаться.",
                         "Для повторения запустите команды из [README](../README.md).", ""]
        self.examples = []
        self.number = 0

    def record(self, path):
        path.write_text("\n".join(self.heading + self.contents + [""] + self.examples), encoding="utf-8")

    def stage(self, title):
        anchor = re.sub(r"[^\w -]", "", title.lower()).replace(" ", "-")
        self.contents.append(f"- [{title}](#{anchor})")
        if self.step:
            input("\nEnter → " + title)
        else:
            print("\n" + title)
        self.examples.extend(["## " + title, ""])

    def call(self, actor, method, path, status=200, body=None):
        headers = {"X-Role": "company" if actor else "recruiter"}
        if actor:
            headers["X-Company-Id"] = str(actor)
        data = None
        if body is not None:
            headers["Content-Type"] = "application/json"
            data = json.dumps(body, ensure_ascii=False).encode()
        request = Request(self.base + path, data=data, method=method, headers=headers)
        try:
            response = urlopen(request, timeout=10)
        except HTTPError as error:
            response = error
        with response:
            csv = response.headers.get_content_type() == "text/csv"
            raw = response.read().decode()
            result = raw if csv else json.loads(raw)
            print(f"{['Рекрутер', 'Альфа', 'Бета'][actor]:9} {response.status}  {method:5} {path}")
            if response.status != status:
                raise RuntimeError(f"Ожидался HTTP {status}, получен {response.status}: {raw}")
            if status >= 400:
                print("          ", result["error"])
        self.number += 1
        self.examples.extend([f"### {self.number:02}. {method} {path}", "", "```http", f"{method} {path} HTTP/1.1",
                              "Host: 127.0.0.1:8080", *[f"{k}: {v}" for k, v in headers.items()]])
        if data:
            self.examples.extend(["", data.decode()])
        self.examples.extend(["```", "", f"HTTP {status}", "", "```" + ("csv" if csv else "json"),
                              raw.strip().replace("\r\n", "\n") if csv
                              else json.dumps(result, indent=2, ensure_ascii=False),
                              "```", ""])
        return result

    def run(self, directory):
        call = self.call
        with server(directory) as self.base:
            self.stage("1. Две компании и три кандидата")
            if self.full:
                call(RECRUITER, "GET", "/health")
                call(RECRUITER, "GET", "/me")
                call(ALPHA, "GET", "/me")
                call(ALPHA, "POST", "/vacancies", 400,
                     dict(specialization="Java", min_experience_years=3, salary_budget_max=200000))
            vacancy_ids = {}
            for company, title, spec, years, budget in [
                    (ALPHA, "Java-разработчик", "Java", 3, 200000), (BETA, "QA-инженер", "QA", 2, 150000)]:
                vacancy = call(company, "POST", "/vacancies", 201,
                               dict(title=title, specialization=spec, min_experience_years=years,
                                    salary_budget_max=budget))
                vacancy_ids[company] = vacancy["vacancy_id"]
            alpha_vacancy = f"/vacancies/{vacancy_ids[ALPHA]}"
            beta_vacancy = f"/vacancies/{vacancy_ids[BETA]}"
            call(RECRUITER, "GET", "/vacancies")
            call(ALPHA, "GET", alpha_vacancy)
            call(BETA, "GET", alpha_vacancy, 403)
            call(RECRUITER, "POST", "/candidates", 400,
                 dict(name="Иван", specialization="Java", salary_expectation=180000))
            candidate_ids = {}
            for name, spec, years, salary in [("Иван", "Java", 4, 180000), ("Анна", "Java", 1, 190000),
                                              ("Олег", "QA", 1, 230000)]:
                card = call(RECRUITER, "POST", "/candidates", 201, dict(name=name, specialization=spec,
                            experience_years=years, salary_expectation=salary))
                candidate_ids[name] = card["candidate_id"]
            names = {value: key for key, value in candidate_ids.items()}
            ivan, anna, oleg = candidate_ids["Иван"], candidate_ids["Анна"], candidate_ids["Олег"]

            self.stage("2. Подбор по трём критериям")
            for vacancy_path, scores in [(alpha_vacancy, [(ivan, 3), (anna, 2), (oleg, 0)]),
                                         (beta_vacancy, [(ivan, 1), (oleg, 1), (anna, 0)])]:
                expected = sorted(scores, key=lambda pair: (-pair[1], pair[0]))
                ranking = call(RECRUITER, "GET", vacancy_path + "/matches")
                if [(m["candidate_id"], m["score"]) for m in ranking] != expected:
                    raise RuntimeError("Неверный порядок или баллы")
                print("  Кандидат   Балл  Специализация   Опыт   Зарплата")
                for match in ranking:
                    spec, exp, salary = ["✓" if match[k]["met"] else "×"
                                         for k in ("specialization", "experience", "salary")]
                    name = match["name"]
                    if name != names[match["candidate_id"]]:
                        raise RuntimeError("Имя не соответствует ID кандидата")
                    print(f"  {name:10} {match['score']}/3   {spec:^13}  {exp:^4}   {salary:^8}")
                if vacancy_path == alpha_vacancy:
                    print("  Анна ·", ranking[1]["experience"]["explanation"])

            self.stage("3. Предложение и проверка прав")
            alpha_applications = alpha_vacancy + "/applications"
            call(ALPHA, "GET", f"/candidates/{ivan}", 403)
            ivan_proposal = call(RECRUITER, "POST", alpha_applications, 201, {"candidate_id": ivan})
            anna_proposal = call(RECRUITER, "POST", alpha_applications, 201, {"candidate_id": anna})
            ivan_application = f"/applications/{ivan_proposal['application_id']}"
            anna_application = f"/applications/{anna_proposal['application_id']}"
            call(ALPHA, "GET", f"/candidates/{ivan}")
            call(ALPHA, "GET", alpha_applications)
            call(RECRUITER, "POST", alpha_applications, 409, {"candidate_id": ivan})
            call(ALPHA, "POST", ivan_application + "/confirm-offer", 409)
            if self.full:
                call(BETA, "GET", alpha_applications, 403)
                call(BETA, "GET", ivan_application + "/history", 403)
                call(RECRUITER, "POST", ivan_application + "/accept", 403)
                call(ALPHA, "POST", ivan_application + "/reject", 400, {"reason": " "})
                call(RECRUITER, "GET", ivan_application + "/checklist", 404)
                proposals = call(ALPHA, "GET", alpha_applications)
                events = call(ALPHA, "GET", ivan_application + "/history")
                if [row["status"] for row in proposals] != ["proposed", "proposed"] or len(events) != 1:
                    raise RuntimeError("Ошибочные запросы изменили предложения или историю")
            call(ALPHA, "POST", ivan_application + "/accept")
            call(BETA, "POST", ivan_application + "/confirm-offer", 403)

            self.stage("4. Офер и релокация")
            call(ALPHA, "POST", ivan_application + "/confirm-offer")
            call(ALPHA, "POST", ivan_application + "/confirm-offer", 409)
            if self.full:
                events = call(ALPHA, "GET", ivan_application + "/history")
                if [e["to_status"] for e in events] != ["proposed", "accepted", "offer_confirmed"]:
                    raise RuntimeError("Повторное подтверждение изменило историю")
                call(ALPHA, "GET", ivan_application + "/checklist", 403)
            checklist = ivan_application + "/checklist"
            items = call(RECRUITER, "GET", checklist)
            template = {"виза", "жильё", "первичное обустройство", "разрешение на работу"}
            if (len(items) != len(template) or {i["item_name"] for i in items} != template
                    or any(i["completed"] or i["application_id"] != ivan_proposal["application_id"] for i in items)):
                raise RuntimeError("Некорректный чек-лист")
            print("  " + " · ".join(i["item_name"] for i in items))

            self.stage("5. Выход, закрытие и история")
            call(RECRUITER, "POST", alpha_vacancy + "/close", 409)
            call(RECRUITER, "POST", ivan_application + "/start")
            call(RECRUITER, "POST", alpha_vacancy + "/close")
            call(ALPHA, "POST", anna_application + "/accept", 409)
            call(RECRUITER, "POST", alpha_applications, 409, {"candidate_id": oleg})
            updated = call(RECRUITER, "PATCH", checklist, 200, {"item_name": "виза"})
            repeated = call(RECRUITER, "PATCH", checklist, 200, {"item_name": "виза"})
            done = [item["item_name"] for item in updated if item["completed"]]
            if done != ["виза"] or len(updated) != 4 or repeated != updated:
                raise RuntimeError("Неверная отметка визы или повтор изменил чек-лист")
            print(f"  Виза оформлена. Готово {len(done)} из {len(updated)}.")
            history = call(ALPHA, "GET", ivan_application + "/history")
            states = [event["to_status"] for event in history]
            if states != ["proposed", "accepted", "offer_confirmed", "started"]:
                raise RuntimeError("Неверная история найма Ивана")
            print("  Иван · " + " → ".join(states))
            beta_applications = beta_vacancy + "/applications"
            oleg_proposal = call(RECRUITER, "POST", beta_applications, 201, {"candidate_id": oleg})
            oleg_application_id = oleg_proposal["application_id"]
            if call(BETA, "GET", beta_applications)[0]["application_id"] != oleg_application_id:
                raise RuntimeError("«Бета» не видит предложение Олега")
            oleg_application = f"/applications/{oleg_application_id}"
            call(BETA, "POST", oleg_application + "/reject", 200, {"reason": "Недостаточно опыта"})
            rejection = call(BETA, "GET", oleg_application + "/history")[-1]
            if rejection["to_status"] != "rejected" or rejection["reason"] != "Недостаточно опыта":
                raise RuntimeError("История не содержит решения «Беты» с причиной отказа")
            print(f"  «Бета» отказала Олегу. Причина — «{rejection['reason']}».")

            self.stage("6. Сводка и CSV")
            summary = call(RECRUITER, "GET", "/analytics")
            alpha = call(ALPHA, "GET", "/analytics")
            counts = dict(proposed=1, accepted=0, rejected=1, offer_confirmed=0, started=1)
            if summary != dict(vacancies=dict(open=1, closed=1), applications=counts):
                raise RuntimeError("Сводка рекрутера не совпала с результатами найма")
            if alpha != dict(vacancies=dict(open=0, closed=1), applications=dict(counts, rejected=0)):
                raise RuntimeError("Сводка компании должна учитывать только её вакансию")
            print("  Вакансии ·", json.dumps(summary["vacancies"]))
            print("  Кандидатуры ·", "  ".join(f"{key}={value}" for key, value in summary["applications"].items()))
            print(f"  Отказы компаний · всего {summary['applications']['rejected']}, "
                  f"у «Альфы» {alpha['applications']['rejected']}.")
            breakdown = call(RECRUITER, "GET", "/analytics/vacancies")
            if breakdown != [dict(vacancy_id=vacancy_ids[ALPHA], applications=2),
                             dict(vacancy_id=vacancy_ids[BETA], applications=1)]:
                raise RuntimeError("Неверное количество предложений по вакансиям")
            for row in breakdown:
                print(f"  Вакансия {row['vacancy_id']} · предложений {row['applications']}")
            export = call(ALPHA, "GET", alpha_applications + ".csv")
            if export.splitlines() != ["application_id,candidate_id,status",
                                       f"{ivan_proposal['application_id']},{ivan},started",
                                       f"{anna_proposal['application_id']},{anna},proposed"]:
                raise RuntimeError("CSV не совпадает с итогом найма")
            print(export.strip())
            snapshots = {}
            if self.full:
                call(ALPHA, "GET", "/vacancies")
                call(BETA, "GET", "/analytics")
                for path in ["/vacancies", alpha_applications, beta_applications, oleg_application + "/history",
                             *[f"/candidates/{key}" for key in candidate_ids.values()]]:
                    snapshots[path] = call(RECRUITER, "GET", path)
                if [row["status"] for row in snapshots[alpha_applications]] != ["started", "proposed"]:
                    raise RuntimeError("Статусы после закрытия вакансии неверны")

        self.stage("7. Повторный запуск с той же базой")
        with server(directory) as self.base:
            for path, before in [("/analytics", summary), (checklist, updated),
                                 (ivan_application + "/history", history), *snapshots.items()]:
                if call(RECRUITER, "GET", path) != before:
                    raise RuntimeError("Состояние изменилось после перезапуска: " + path)
            print("Сводка, история и отметки совпадают.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--full", action="store_true", help="расширенная проверка API и сохранности данных")
    parser.add_argument("--step", action="store_true", help="пауза перед каждым этапом")
    parser.add_argument("--record", type=Path, help="записать примеры HTTP в Markdown")
    options = parser.parse_args()
    if not LIB.is_dir():
        parser.error("Сначала выполните ./gradlew installDist")
    demo = Demo(options.step, options.full)
    with tempfile.TemporaryDirectory() as work:
        demo.run(work)
    if options.record:
        demo.record(options.record)
