# What did answer verification change?

[Русский](#ru) · [Six paired runs as CSV](paired-results.csv) · [Screen filtering tests](BENCHMARK.md)

These are **historical measurements**, not accuracy claims for 3.4.4. Each comparison reuses the first answer produced inside Kadr. The baseline includes the app’s input preparation, instructions and grouping. No separate consumer chat window or unassisted one-image API request was measured by these trials.

## Paired Windows trials

Three sets of 1,000 single-answer questions per language, five per synthetic screenshot. The baseline was GPT-6.1 Terra before further checks. Each question was scored against the same key before and after review. Missing answers count as errors. The final cost includes initial requests. The single-pass and final columns describe alternatives, so do not add them together.

| Language and version | Initial matches | Final matches | Fixed / harmed | Estimated USD per 1,000, first → final |
|---|---:|---:|---:|---:|
| Russian 3.3.5 | 2,889/3,000 (96.30%) | 2,896/3,000 (96.53%) | 8 / 1 | 0.37686 → 0.42396 |
| English 3.3.4 | 2,951/3,000 (98.37%) | 2,952/3,000 (98.40%) | 3 / 2 | 0.34675 → 0.39898 |

Review touched 146 Russian and 499 English questions. The net gain was 7 and 1, respectively. The additional spend across **all three runs** was $0.1412924 and $0.1566983. Each English run met both goals of 97% and $0.60 per 1,000 with or without review. No Russian run in this comparison met the accuracy goal.

The [CSV](paired-results.csv) contains aggregate counts per set and token-based estimates at the historical rates. Costs were recalculated from the retained usage records and matched the run summaries. These are not invoices. The raw provider logs and question banks are excluded from the repository. The data lets readers reproduce the aggregates only.

## Other archived trials

| Client | Sample | Before → after | Interpretation |
|---|---|---:|---|
| Redmi Pad SE 3.0.0 | 2,000 mixed tasks | 1,853 → 1,881 | 30 fixed, 2 harmed. |
| Redmi Pad SE 3.0.9 | Two new sets of 1,000 multiple-choice questions | 1,953 → 1,952 | 1 fixed, 2 harmed. The final 97.60% was already exceeded before review. |
| Windows 3.3.8 | 1,000 Russian questions, series A | 935 → 939 | 4 fixed, none harmed. Cost rose from $0.37189 to $0.47320. [Protocol](VALIDATION-338.md) |

The earlier Redmi trials used different strategies and question mixes. The language sets use different sources and app versions. Do not pool these rows or infer that a language, model or release is intrinsically better. Source keys can be ambiguous. Five questions per image also share context and cost. None of these trials estimates performance on free-form proofs or the new website examples.

<a id="ru"></a>

## Что давала перепроверка

В качестве базы взят первый ответ **внутри Кадра**. До него приложение уже подготовило снимок и инструкции. В этих сериях не было отдельной контрольной группы с обычным чатом и одним снимком без обработки. Заявлять о превосходстве над ChatGPT или о точности версии 3.4.4 на основании этих данных нельзя.

| Серия | До проверки | После | Исправлено / испорчено | Доллары за 1 000, до → после |
|---|---:|---:|---:|---:|
| Windows 3.3.5, русский | 96,30% | 96,53% | 8 / 1 | 0,37686 → 0,42396 |
| Windows 3.3.4, английский | 98,37% | 98,40% | 3 / 2 | 0,34675 → 0,39898 |

Для каждого языка взяли три серии по 1 000 заданий с одним правильным вариантом, по пять вопросов на искусственном снимке. Номер ответа GPT-6.1 Terra и итоговый номер сравнили с одним ключом. Пропуск считали ошибкой. В итоговую стоимость уже входят первичные запросы. Суммы рассчитаны по токенам и тарифам на момент прогона. В [CSV](paired-results.csv) приведены агрегаты, по которым можно пересчитать таблицу. Исходные журналы и тексты банков в проект не включены.

В русских сериях перепроверили 146 заданий и получили ещё 7 совпадений с ключом за дополнительные $0,14129 на 3 000 вопросов. В английских проверили 499 и получили ещё одно совпадение за $0,15670. На английском обе стратегии выполнили цели 97% и $0,60 на тысячу во всех трёх сериях. На русском ни одна серия не достигла 97%.

На Redmi Pad SE в 3.0.0 среди 2 000 смешанных заданий точность выросла с 92,65% до 94,05%. Перепроверка исправила 30 ответов и испортила два. В 3.0.9 на двух новых наборах тестов она, наоборот, снизила итог с 1 953 до 1 952 верных из 2 000. На другом банке русских вопросов в 3.3.8 показатель вырос с 935 до 939 из 1 000. [Состав серии A и ограничения](VALIDATION-338.md).

По этим результатам перепроверка иногда помогает, но не гарантирует выигрыш. Различаются версии, исходные модели, источники и типы заданий. Ключи могут содержать ошибки. Результаты нельзя переносить на доказательства, развёрнутые решения и примеры на сайте.
