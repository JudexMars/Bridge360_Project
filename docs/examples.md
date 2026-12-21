# Bridge360 · Запросы и фактические ответы

Чистая база, два запуска сервиса. Время событий и ID при повторном прогоне могут отличаться.
Для повторения запустите команды из [README](../README.md).

- [1. Две компании и три кандидата](#1-две-компании-и-три-кандидата)
- [2. Подбор по трём критериям](#2-подбор-по-трём-критериям)
- [3. Предложение и проверка прав](#3-предложение-и-проверка-прав)
- [4. Офер и релокация](#4-офер-и-релокация)
- [5. Выход, закрытие и история](#5-выход-закрытие-и-история)
- [6. Сводка и CSV](#6-сводка-и-csv)
- [7. Повторный запуск с той же базой](#7-повторный-запуск-с-той-же-базой)

## 1. Две компании и три кандидата

### 01. GET /health

```http
GET /health HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "status": "ok"
}
```

### 02. GET /me

```http
GET /me HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "role": "recruiter"
}
```

### 03. GET /me

```http
GET /me HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
{
  "role": "company",
  "company_id": 1
}
```

### 04. POST /vacancies

```http
POST /vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
Content-Type: application/json

{"specialization": "Java", "min_experience_years": 3, "salary_budget_max": 200000}
```

HTTP 400

```json
{
  "error": "title is required"
}
```

### 05. POST /vacancies

```http
POST /vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
Content-Type: application/json

{"title": "Java-разработчик", "specialization": "Java", "min_experience_years": 3, "salary_budget_max": 200000}
```

HTTP 201

```json
{
  "vacancy_id": 1,
  "company_id": 1,
  "title": "Java-разработчик",
  "specialization": "Java",
  "min_experience_years": 3,
  "salary_budget_max": 200000,
  "status": "open"
}
```

### 06. POST /vacancies

```http
POST /vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
Content-Type: application/json

{"title": "QA-инженер", "specialization": "QA", "min_experience_years": 2, "salary_budget_max": 150000}
```

HTTP 201

```json
{
  "vacancy_id": 2,
  "company_id": 2,
  "title": "QA-инженер",
  "specialization": "QA",
  "min_experience_years": 2,
  "salary_budget_max": 150000,
  "status": "open"
}
```

### 07. GET /vacancies

```http
GET /vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "vacancy_id": 1,
    "company_id": 1,
    "title": "Java-разработчик",
    "specialization": "Java",
    "min_experience_years": 3,
    "salary_budget_max": 200000,
    "status": "open"
  },
  {
    "vacancy_id": 2,
    "company_id": 2,
    "title": "QA-инженер",
    "specialization": "QA",
    "min_experience_years": 2,
    "salary_budget_max": 150000,
    "status": "open"
  }
]
```

### 08. GET /vacancies/1

```http
GET /vacancies/1 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
{
  "vacancy_id": 1,
  "company_id": 1,
  "title": "Java-разработчик",
  "specialization": "Java",
  "min_experience_years": 3,
  "salary_budget_max": 200000,
  "status": "open"
}
```

### 09. GET /vacancies/1

```http
GET /vacancies/1 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
```

HTTP 403

```json
{
  "error": "Resource belongs to another company"
}
```

### 10. POST /candidates

```http
POST /candidates HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"name": "Иван", "specialization": "Java", "salary_expectation": 180000}
```

HTTP 400

```json
{
  "error": "experience_years is required"
}
```

### 11. POST /candidates

```http
POST /candidates HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"name": "Иван", "specialization": "Java", "experience_years": 4, "salary_expectation": 180000}
```

HTTP 201

```json
{
  "candidate_id": 1,
  "name": "Иван",
  "specialization": "Java",
  "experience_years": 4,
  "salary_expectation": 180000
}
```

### 12. POST /candidates

```http
POST /candidates HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"name": "Анна", "specialization": "Java", "experience_years": 1, "salary_expectation": 190000}
```

HTTP 201

```json
{
  "candidate_id": 2,
  "name": "Анна",
  "specialization": "Java",
  "experience_years": 1,
  "salary_expectation": 190000
}
```

### 13. POST /candidates

```http
POST /candidates HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"name": "Олег", "specialization": "QA", "experience_years": 1, "salary_expectation": 230000}
```

HTTP 201

```json
{
  "candidate_id": 3,
  "name": "Олег",
  "specialization": "QA",
  "experience_years": 1,
  "salary_expectation": 230000
}
```

## 2. Подбор по трём критериям

### 14. GET /vacancies/1/matches

```http
GET /vacancies/1/matches HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "candidate_id": 1,
    "name": "Иван",
    "score": 3,
    "specialization": {
      "met": true,
      "explanation": "Специализация совпадает. Специализация кандидата — Java, требуется Java."
    },
    "experience": {
      "met": true,
      "explanation": "Опыта достаточно. Опыт кандидата — 4, требуется не менее 3 (в годах)."
    },
    "salary": {
      "met": true,
      "explanation": "Ожидания укладываются в бюджет. Ожидания кандидата — 180000, бюджет — до 200000."
    }
  },
  {
    "candidate_id": 2,
    "name": "Анна",
    "score": 2,
    "specialization": {
      "met": true,
      "explanation": "Специализация совпадает. Специализация кандидата — Java, требуется Java."
    },
    "experience": {
      "met": false,
      "explanation": "Опыта меньше требуемого. Опыт кандидата — 1, требуется не менее 3 (в годах)."
    },
    "salary": {
      "met": true,
      "explanation": "Ожидания укладываются в бюджет. Ожидания кандидата — 190000, бюджет — до 200000."
    }
  },
  {
    "candidate_id": 3,
    "name": "Олег",
    "score": 0,
    "specialization": {
      "met": false,
      "explanation": "Специализация различается. Специализация кандидата — QA, требуется Java."
    },
    "experience": {
      "met": false,
      "explanation": "Опыта меньше требуемого. Опыт кандидата — 1, требуется не менее 3 (в годах)."
    },
    "salary": {
      "met": false,
      "explanation": "Ожидания превышают бюджет. Ожидания кандидата — 230000, бюджет — до 200000."
    }
  }
]
```

### 15. GET /vacancies/2/matches

```http
GET /vacancies/2/matches HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "candidate_id": 1,
    "name": "Иван",
    "score": 1,
    "specialization": {
      "met": false,
      "explanation": "Специализация различается. Специализация кандидата — Java, требуется QA."
    },
    "experience": {
      "met": true,
      "explanation": "Опыта достаточно. Опыт кандидата — 4, требуется не менее 2 (в годах)."
    },
    "salary": {
      "met": false,
      "explanation": "Ожидания превышают бюджет. Ожидания кандидата — 180000, бюджет — до 150000."
    }
  },
  {
    "candidate_id": 3,
    "name": "Олег",
    "score": 1,
    "specialization": {
      "met": true,
      "explanation": "Специализация совпадает. Специализация кандидата — QA, требуется QA."
    },
    "experience": {
      "met": false,
      "explanation": "Опыта меньше требуемого. Опыт кандидата — 1, требуется не менее 2 (в годах)."
    },
    "salary": {
      "met": false,
      "explanation": "Ожидания превышают бюджет. Ожидания кандидата — 230000, бюджет — до 150000."
    }
  },
  {
    "candidate_id": 2,
    "name": "Анна",
    "score": 0,
    "specialization": {
      "met": false,
      "explanation": "Специализация различается. Специализация кандидата — Java, требуется QA."
    },
    "experience": {
      "met": false,
      "explanation": "Опыта меньше требуемого. Опыт кандидата — 1, требуется не менее 2 (в годах)."
    },
    "salary": {
      "met": false,
      "explanation": "Ожидания превышают бюджет. Ожидания кандидата — 190000, бюджет — до 150000."
    }
  }
]
```

## 3. Предложение и проверка прав

### 16. GET /candidates/1

```http
GET /candidates/1 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 403

```json
{
  "error": "Candidate was not proposed to this company"
}
```

### 17. POST /vacancies/1/applications

```http
POST /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"candidate_id": 1}
```

HTTP 201

```json
{
  "application_id": 1,
  "vacancy_id": 1,
  "candidate_id": 1,
  "status": "proposed"
}
```

### 18. POST /vacancies/1/applications

```http
POST /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"candidate_id": 2}
```

HTTP 201

```json
{
  "application_id": 2,
  "vacancy_id": 1,
  "candidate_id": 2,
  "status": "proposed"
}
```

### 19. GET /candidates/1

```http
GET /candidates/1 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
{
  "candidate_id": 1,
  "name": "Иван",
  "specialization": "Java",
  "experience_years": 4,
  "salary_expectation": 180000
}
```

### 20. GET /vacancies/1/applications

```http
GET /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "status": "proposed",
    "candidate": {
      "candidate_id": 1,
      "name": "Иван",
      "specialization": "Java",
      "experience_years": 4,
      "salary_expectation": 180000
    }
  },
  {
    "application_id": 2,
    "status": "proposed",
    "candidate": {
      "candidate_id": 2,
      "name": "Анна",
      "specialization": "Java",
      "experience_years": 1,
      "salary_expectation": 190000
    }
  }
]
```

### 21. POST /vacancies/1/applications

```http
POST /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"candidate_id": 1}
```

HTTP 409

```json
{
  "error": "Record already exists"
}
```

### 22. POST /applications/1/confirm-offer

```http
POST /applications/1/confirm-offer HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 409

```json
{
  "error": "Cannot change status from proposed to offer_confirmed"
}
```

### 23. GET /vacancies/1/applications

```http
GET /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
```

HTTP 403

```json
{
  "error": "Resource belongs to another company"
}
```

### 24. GET /applications/1/history

```http
GET /applications/1/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
```

HTTP 403

```json
{
  "error": "Resource belongs to another company"
}
```

### 25. POST /applications/1/accept

```http
POST /applications/1/accept HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 403

```json
{
  "error": "Operation not permitted for this role"
}
```

### 26. POST /applications/1/reject

```http
POST /applications/1/reject HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
Content-Type: application/json

{"reason": " "}
```

HTTP 400

```json
{
  "error": "reason is required"
}
```

### 27. GET /applications/1/checklist

```http
GET /applications/1/checklist HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 404

```json
{
  "error": "Checklist not found"
}
```

### 28. GET /vacancies/1/applications

```http
GET /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "status": "proposed",
    "candidate": {
      "candidate_id": 1,
      "name": "Иван",
      "specialization": "Java",
      "experience_years": 4,
      "salary_expectation": 180000
    }
  },
  {
    "application_id": 2,
    "status": "proposed",
    "candidate": {
      "candidate_id": 2,
      "name": "Анна",
      "specialization": "Java",
      "experience_years": 1,
      "salary_expectation": 190000
    }
  }
]
```

### 29. GET /applications/1/history

```http
GET /applications/1/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
[
  {
    "changed_at": "2026-12-21T20:56:39.187731+03:00",
    "from_status": null,
    "to_status": "proposed",
    "actor_role": "recruiter",
    "reason": null
  }
]
```

### 30. POST /applications/1/accept

```http
POST /applications/1/accept HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
{
  "application_id": 1,
  "vacancy_id": 1,
  "candidate_id": 1,
  "status": "accepted"
}
```

### 31. POST /applications/1/confirm-offer

```http
POST /applications/1/confirm-offer HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
```

HTTP 403

```json
{
  "error": "Resource belongs to another company"
}
```

## 4. Офер и релокация

### 32. POST /applications/1/confirm-offer

```http
POST /applications/1/confirm-offer HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
{
  "application_id": 1,
  "vacancy_id": 1,
  "candidate_id": 1,
  "status": "offer_confirmed"
}
```

### 33. POST /applications/1/confirm-offer

```http
POST /applications/1/confirm-offer HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 409

```json
{
  "error": "Cannot change status from offer_confirmed to offer_confirmed"
}
```

### 34. GET /applications/1/history

```http
GET /applications/1/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
[
  {
    "changed_at": "2026-12-21T20:56:39.187731+03:00",
    "from_status": null,
    "to_status": "proposed",
    "actor_role": "recruiter",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.236532+03:00",
    "from_status": "proposed",
    "to_status": "accepted",
    "actor_role": "company",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.243885+03:00",
    "from_status": "accepted",
    "to_status": "offer_confirmed",
    "actor_role": "company",
    "reason": null
  }
]
```

### 35. GET /applications/1/checklist

```http
GET /applications/1/checklist HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 403

```json
{
  "error": "Operation not permitted for this role"
}
```

### 36. GET /applications/1/checklist

```http
GET /applications/1/checklist HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "item_name": "виза",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "жильё",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "первичное обустройство",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "разрешение на работу",
    "completed": false
  }
]
```

## 5. Выход, закрытие и история

### 37. POST /vacancies/1/close

```http
POST /vacancies/1/close HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 409

```json
{
  "error": "No candidate has started work"
}
```

### 38. POST /applications/1/start

```http
POST /applications/1/start HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "application_id": 1,
  "vacancy_id": 1,
  "candidate_id": 1,
  "status": "started"
}
```

### 39. POST /vacancies/1/close

```http
POST /vacancies/1/close HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "vacancy_id": 1,
  "company_id": 1,
  "title": "Java-разработчик",
  "specialization": "Java",
  "min_experience_years": 3,
  "salary_budget_max": 200000,
  "status": "closed"
}
```

### 40. POST /applications/2/accept

```http
POST /applications/2/accept HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 409

```json
{
  "error": "Vacancy is closed"
}
```

### 41. POST /vacancies/1/applications

```http
POST /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"candidate_id": 3}
```

HTTP 409

```json
{
  "error": "Vacancy is closed"
}
```

### 42. PATCH /applications/1/checklist

```http
PATCH /applications/1/checklist HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"item_name": "виза"}
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "item_name": "виза",
    "completed": true
  },
  {
    "application_id": 1,
    "item_name": "жильё",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "первичное обустройство",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "разрешение на работу",
    "completed": false
  }
]
```

### 43. PATCH /applications/1/checklist

```http
PATCH /applications/1/checklist HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"item_name": "виза"}
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "item_name": "виза",
    "completed": true
  },
  {
    "application_id": 1,
    "item_name": "жильё",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "первичное обустройство",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "разрешение на работу",
    "completed": false
  }
]
```

### 44. GET /applications/1/history

```http
GET /applications/1/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
[
  {
    "changed_at": "2026-12-21T20:56:39.187731+03:00",
    "from_status": null,
    "to_status": "proposed",
    "actor_role": "recruiter",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.236532+03:00",
    "from_status": "proposed",
    "to_status": "accepted",
    "actor_role": "company",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.243885+03:00",
    "from_status": "accepted",
    "to_status": "offer_confirmed",
    "actor_role": "company",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.267819+03:00",
    "from_status": "offer_confirmed",
    "to_status": "started",
    "actor_role": "recruiter",
    "reason": null
  }
]
```

### 45. POST /vacancies/2/applications

```http
POST /vacancies/2/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
Content-Type: application/json

{"candidate_id": 3}
```

HTTP 201

```json
{
  "application_id": 4,
  "vacancy_id": 2,
  "candidate_id": 3,
  "status": "proposed"
}
```

### 46. GET /vacancies/2/applications

```http
GET /vacancies/2/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
```

HTTP 200

```json
[
  {
    "application_id": 4,
    "status": "proposed",
    "candidate": {
      "candidate_id": 3,
      "name": "Олег",
      "specialization": "QA",
      "experience_years": 1,
      "salary_expectation": 230000
    }
  }
]
```

### 47. POST /applications/4/reject

```http
POST /applications/4/reject HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
Content-Type: application/json

{"reason": "Недостаточно опыта"}
```

HTTP 200

```json
{
  "application_id": 4,
  "vacancy_id": 2,
  "candidate_id": 3,
  "status": "rejected"
}
```

### 48. GET /applications/4/history

```http
GET /applications/4/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
```

HTTP 200

```json
[
  {
    "changed_at": "2026-12-21T20:56:39.294448+03:00",
    "from_status": null,
    "to_status": "proposed",
    "actor_role": "recruiter",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.301992+03:00",
    "from_status": "proposed",
    "to_status": "rejected",
    "actor_role": "company",
    "reason": "Недостаточно опыта"
  }
]
```

## 6. Сводка и CSV

### 49. GET /analytics

```http
GET /analytics HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "vacancies": {
    "open": 1,
    "closed": 1
  },
  "applications": {
    "proposed": 1,
    "accepted": 0,
    "rejected": 1,
    "offer_confirmed": 0,
    "started": 1
  }
}
```

### 50. GET /analytics

```http
GET /analytics HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
{
  "vacancies": {
    "open": 0,
    "closed": 1
  },
  "applications": {
    "proposed": 1,
    "accepted": 0,
    "rejected": 0,
    "offer_confirmed": 0,
    "started": 1
  }
}
```

### 51. GET /analytics/vacancies

```http
GET /analytics/vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "vacancy_id": 1,
    "applications": 2
  },
  {
    "vacancy_id": 2,
    "applications": 1
  }
]
```

### 52. GET /vacancies/1/applications.csv

```http
GET /vacancies/1/applications.csv HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```csv
application_id,candidate_id,status
1,1,started
2,2,proposed
```

### 53. GET /vacancies

```http
GET /vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 1
```

HTTP 200

```json
[
  {
    "vacancy_id": 1,
    "company_id": 1,
    "title": "Java-разработчик",
    "specialization": "Java",
    "min_experience_years": 3,
    "salary_budget_max": 200000,
    "status": "closed"
  }
]
```

### 54. GET /analytics

```http
GET /analytics HTTP/1.1
Host: 127.0.0.1:8080
X-Role: company
X-Company-Id: 2
```

HTTP 200

```json
{
  "vacancies": {
    "open": 1,
    "closed": 0
  },
  "applications": {
    "proposed": 0,
    "accepted": 0,
    "rejected": 1,
    "offer_confirmed": 0,
    "started": 0
  }
}
```

### 55. GET /vacancies

```http
GET /vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "vacancy_id": 1,
    "company_id": 1,
    "title": "Java-разработчик",
    "specialization": "Java",
    "min_experience_years": 3,
    "salary_budget_max": 200000,
    "status": "closed"
  },
  {
    "vacancy_id": 2,
    "company_id": 2,
    "title": "QA-инженер",
    "specialization": "QA",
    "min_experience_years": 2,
    "salary_budget_max": 150000,
    "status": "open"
  }
]
```

### 56. GET /vacancies/1/applications

```http
GET /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "status": "started",
    "candidate": {
      "candidate_id": 1,
      "name": "Иван",
      "specialization": "Java",
      "experience_years": 4,
      "salary_expectation": 180000
    }
  },
  {
    "application_id": 2,
    "status": "proposed",
    "candidate": {
      "candidate_id": 2,
      "name": "Анна",
      "specialization": "Java",
      "experience_years": 1,
      "salary_expectation": 190000
    }
  }
]
```

### 57. GET /vacancies/2/applications

```http
GET /vacancies/2/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "application_id": 4,
    "status": "rejected",
    "candidate": {
      "candidate_id": 3,
      "name": "Олег",
      "specialization": "QA",
      "experience_years": 1,
      "salary_expectation": 230000
    }
  }
]
```

### 58. GET /applications/4/history

```http
GET /applications/4/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "changed_at": "2026-12-21T20:56:39.294448+03:00",
    "from_status": null,
    "to_status": "proposed",
    "actor_role": "recruiter",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.301992+03:00",
    "from_status": "proposed",
    "to_status": "rejected",
    "actor_role": "company",
    "reason": "Недостаточно опыта"
  }
]
```

### 59. GET /candidates/1

```http
GET /candidates/1 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "candidate_id": 1,
  "name": "Иван",
  "specialization": "Java",
  "experience_years": 4,
  "salary_expectation": 180000
}
```

### 60. GET /candidates/2

```http
GET /candidates/2 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "candidate_id": 2,
  "name": "Анна",
  "specialization": "Java",
  "experience_years": 1,
  "salary_expectation": 190000
}
```

### 61. GET /candidates/3

```http
GET /candidates/3 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "candidate_id": 3,
  "name": "Олег",
  "specialization": "QA",
  "experience_years": 1,
  "salary_expectation": 230000
}
```

## 7. Повторный запуск с той же базой

### 62. GET /analytics

```http
GET /analytics HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "vacancies": {
    "open": 1,
    "closed": 1
  },
  "applications": {
    "proposed": 1,
    "accepted": 0,
    "rejected": 1,
    "offer_confirmed": 0,
    "started": 1
  }
}
```

### 63. GET /applications/1/checklist

```http
GET /applications/1/checklist HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "item_name": "виза",
    "completed": true
  },
  {
    "application_id": 1,
    "item_name": "жильё",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "первичное обустройство",
    "completed": false
  },
  {
    "application_id": 1,
    "item_name": "разрешение на работу",
    "completed": false
  }
]
```

### 64. GET /applications/1/history

```http
GET /applications/1/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "changed_at": "2026-12-21T20:56:39.187731+03:00",
    "from_status": null,
    "to_status": "proposed",
    "actor_role": "recruiter",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.236532+03:00",
    "from_status": "proposed",
    "to_status": "accepted",
    "actor_role": "company",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.243885+03:00",
    "from_status": "accepted",
    "to_status": "offer_confirmed",
    "actor_role": "company",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.267819+03:00",
    "from_status": "offer_confirmed",
    "to_status": "started",
    "actor_role": "recruiter",
    "reason": null
  }
]
```

### 65. GET /vacancies

```http
GET /vacancies HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "vacancy_id": 1,
    "company_id": 1,
    "title": "Java-разработчик",
    "specialization": "Java",
    "min_experience_years": 3,
    "salary_budget_max": 200000,
    "status": "closed"
  },
  {
    "vacancy_id": 2,
    "company_id": 2,
    "title": "QA-инженер",
    "specialization": "QA",
    "min_experience_years": 2,
    "salary_budget_max": 150000,
    "status": "open"
  }
]
```

### 66. GET /vacancies/1/applications

```http
GET /vacancies/1/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "application_id": 1,
    "status": "started",
    "candidate": {
      "candidate_id": 1,
      "name": "Иван",
      "specialization": "Java",
      "experience_years": 4,
      "salary_expectation": 180000
    }
  },
  {
    "application_id": 2,
    "status": "proposed",
    "candidate": {
      "candidate_id": 2,
      "name": "Анна",
      "specialization": "Java",
      "experience_years": 1,
      "salary_expectation": 190000
    }
  }
]
```

### 67. GET /vacancies/2/applications

```http
GET /vacancies/2/applications HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "application_id": 4,
    "status": "rejected",
    "candidate": {
      "candidate_id": 3,
      "name": "Олег",
      "specialization": "QA",
      "experience_years": 1,
      "salary_expectation": 230000
    }
  }
]
```

### 68. GET /applications/4/history

```http
GET /applications/4/history HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
[
  {
    "changed_at": "2026-12-21T20:56:39.294448+03:00",
    "from_status": null,
    "to_status": "proposed",
    "actor_role": "recruiter",
    "reason": null
  },
  {
    "changed_at": "2026-12-21T20:56:39.301992+03:00",
    "from_status": "proposed",
    "to_status": "rejected",
    "actor_role": "company",
    "reason": "Недостаточно опыта"
  }
]
```

### 69. GET /candidates/1

```http
GET /candidates/1 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "candidate_id": 1,
  "name": "Иван",
  "specialization": "Java",
  "experience_years": 4,
  "salary_expectation": 180000
}
```

### 70. GET /candidates/2

```http
GET /candidates/2 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "candidate_id": 2,
  "name": "Анна",
  "specialization": "Java",
  "experience_years": 1,
  "salary_expectation": 190000
}
```

### 71. GET /candidates/3

```http
GET /candidates/3 HTTP/1.1
Host: 127.0.0.1:8080
X-Role: recruiter
```

HTTP 200

```json
{
  "candidate_id": 3,
  "name": "Олег",
  "specialization": "QA",
  "experience_years": 1,
  "salary_expectation": 230000
}
```
