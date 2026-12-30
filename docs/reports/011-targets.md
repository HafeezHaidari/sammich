# Report 011: Suggest and plan targets

Result: done. All acceptance criteria pass.

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `targets/SuggestionRules.java` | formula, checks and assumptions. All limits, factors and constants of a suggestion, each with its source. |
| `targets/SuggestionService.java` | takes the current year from the configured timezone. No access to the database. |
| `targets/SuggestionInput.java`, `Suggestion.java` | input and result. `toString` of the input shows no values. |
| `targets/SuggestTargetsTool.java`, `GetTargetsTool.java` | new tools |
| `targets/SetTargetsTool.java` | `effectiveFrom`, `warnings`, new texts |
| `targets/TargetRules.java` | start date, minimum of 800 kcal, both warnings |
| `targets/TargetService.java` | start date when saving, history, deletion of upcoming targets |
| `targets/TargetController.java` | `GET /targets/history`, `DELETE /targets/{date}`, new response of `PUT` |
| `targets/TargetsInput.java`, `SavedTargets.java`, `TargetHistory.java`, `TargetWarning.java` | data |
| `common/Dates.java` | reading and checking of dates, moved from `meal/` so that targets share it |
| `meal/DayController.java`, `GetDayTool.java`, `MealRules.java` | use `Dates`. `get_day` mentions `targetsSet`. |
| `meal/DayService.java`, `DaySummary.java` | `targetsSet` |
| `auth/Permissions.java` | the two new endpoints, only for `SESSION` |
| `mcp/InputSchema.java` | numbers with both limits, whole numbers without limits |

`backend/src/main/resources/application.yaml`: server instructions.

New tests, below `backend/src/test/java/sammich/`:

| File | Content |
|---|---|
| `targets/SuggestionRulesTests.java` | examples, limits, whole range of inputs |
| `mcp/SuggestTargetsTests.java` | result, warning, rejection, nothing stored, age at the turn of the year |
| `mcp/PlanTargetsTests.java` | start dates, warnings, history, deletion, `targetsSet`, through MCP and REST |

## Changed existing tests

| Test | Reason |
|---|---|
| `DayRestTests`, `MealRestTests`, `EntryRestTests` | `targetsSet` in the expected day summaries |
| `TargetRestTests`: `writesAndReadsTargetsWithDocumentedJson`, `secondPutOnSameDayReplacesAllValues`, `emptyObjectRemovesAllTargetsFromTodayOn`, `acceptsBothOfTwoSimultaneousRequests` | response of `PUT /targets` |
| `TargetRestTests.roundsAcceptedTargets` | kcal below 800. The cases for kcal moved to `roundsAcceptedEnergy`, with 800 as the lower limit. |
| `TargetRestTests.reportsAllErrorsTogether` | `effectiveFrom` is a known field now, so the test sends yesterday. New minimum in the message for kcal. |
| `OtherTimezoneTests.usesConfiguredTimezoneForToday` | response of `PUT /targets` |
| `CredentialTests.changesWithCookieNeedHeader` | the successful request sent 1 kcal, now 2200 |
| `ToolResultTests.setTargetsGivesSameResultAsRest` | result of `set_targets`, response of `PUT /targets` |
| `ToolInputTests` | new minimum in the message for kcal. 13 new cases. |
| `ToolListTests`, `mcp-tools.json` | nine tools instead of seven, new texts |
| `PermissionTests` | only additions: two rows and a row of targets to delete |
| `McpLogHygieneTests` | only an addition: `suggestionsLeaveNoDataInLog` |

## Tool texts

**Server instructions**

> Sammich is the user's own nutrition tracker. It stores food products with the values of their labels, logs meals, and compares each day with the user's targets. The server converts and calculates all values, so label values and amounts are passed on as they are. Energy is always kcal, not kJ. Products are found with search_products before they are saved or logged; when several candidates fit, the user decides. Food without a fitting product can be logged as an estimate, and the user should know that it is one. Targets are suggested by suggest_targets, which does all calculations and saves nothing. Missing inputs are asked for and never guessed, and the daily routine the user describes is matched to an activity level. The suggestion is shown to the user together with its assumptions and warnings, and set_targets is called only after the user has explicitly agreed to the values. Results contain the remaining values of the day and warnings that are meant for the user.

**`suggest_targets`** (Suggest targets, new)

> Calculates daily targets for kcal, protein, carbs and fat of an adult from body data, routine and goal. Nothing is saved, neither the suggestion nor the body data.
>
> All inputs come from the user. Missing ones are asked for and never guessed. The user describes the daily routine, and it is matched to one of the activity levels. All calculations come from the server.
>
> The result contains the targets, how they were calculated, and assumptions and warnings. The suggestion is shown to the user together with its assumptions and warnings. set_targets is called only after the user has explicitly agreed to the values.
>
> Unsafe goals are rejected with the reason and the limit, which are meant for the user. The suggestion does not apply during pregnancy, while breastfeeding, or with an illness or eating disorder.

| Field | Description |
|---|---|
| `heightCm` | Height in cm. |
| `weightKg` | Current body weight in kg. |
| `birthYear` | Year of birth, for example 1990. The age must be from 19 to 100. |
| `sexForFormula` | Sex for the formula, which knows only these two. The user chooses. |
| `activityLevel` | The level that fits the daily routine the user describes. SEDENTARY: only sitting work, little or no exhausting leisure activity. LIGHT: sitting work with some walking and standing, little or no exhausting leisure activity. MODERATE: mostly walking or standing work, or SEDENTARY or LIGHT with 30 to 60 minutes of sport 4 to 5 times a week. HIGH: physically exhausting work, or very active leisure time. |
| `goal` | LOSE, MAINTAIN or GAIN weight. |
| `weeklyRateKg` | Change of weight in kg per week, as a positive number. Required for LOSE and GAIN, not allowed for MAINTAIN. At most 1 kg and 1% of the body weight for LOSE, at most 0.5% of it for GAIN. |

**`get_targets`** (Get targets, new)

> Returns the daily targets for kcal, protein, carbs and fat with the day they start on.
>
> current are the targets that apply today, or null if there are none. upcoming are those that start later, the next one first. history are those that started today or earlier, newest first and at most 100. Targets apply until the next ones start. A value that is not set is null.

**`set_targets`** (Set targets, changed)

> Saves daily targets that apply from a day on, today by default. Past days keep their targets, and targets that start later stay as they are.
>
> It is called only after the user has explicitly agreed to the values. suggest_targets calculates a suggestion.
>
> Omitted values are taken from the targets that apply on the first day, and at least one must be given. A target cannot be removed with this tool.
>
> The result contains all targets that apply from that day on, and the summary of today with the values consumed and remaining for the user. warnings are meant for the user: they say that the energy does not fit the other values or is very low.

| Field | Description |
|---|---|
| `kcal` | Energy per day in kcal, not kJ. Rounded to 1 decimal. |
| `protein` | Protein per day in g. Rounded to 1 decimal. |
| `carbs` | Carbohydrate per day in g. Rounded to 1 decimal. |
| `fat` | Fat per day in g. Rounded to 1 decimal. |
| `effectiveFrom` | First day the targets apply to, in the format 2026-12-29, from today to 365 days ahead. Omitted for today in the user's timezone. |

**`get_day`** (Get day, changed)

> Returns everything logged on a day, with the ID of each entry, and the totals of the day.
>
> For kcal, protein, carbs and fat it contains the consumed value, the target, what remains and the percentage reached. A negative remaining value means that the target is exceeded. Values of a target that is not set are null, and targetsSet is false if there is none for that day. estimatedCount is the number of entries with estimated values.

The remaining fields of `set_targets` changed only in the minimum of kcal.

## Test output

```text
[INFO] Tests run: 1046, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  52.717 s
```

Before this task there were 904 tests.

## Example

From the Compose stack, called with the MCP Inspector 2.21.0. All data is invented.

**Suggestion:** male, 180 cm, 85 kg, born 1990, `LIGHT`, lose 0.5 kg per week

```json
{"saved":false,"targets":{"kcal":2330,"protein":136,"carbs":271,"fat":78},"calculation":{"formula":"Mifflin-St Jeor","age":36,"bmi":26.2,"restingKcal":1800,"activityFactor":1.6,"maintenanceKcal":2880,"adjustmentKcal":-550},"assumptions":["Resting energy is estimated with the Mifflin-St Jeor formula. For about 8 in 10 adults it is within 10% of the measured value, for people with obesity less often.","The age of 36 comes from the year of birth alone. It can be one year too high, which changes the result by about 10 kcal.","The activity factor is 1.6 for LIGHT: sitting work with some walking and standing, little or no exhausting leisure activity.","1 kg of body weight counts as 7700 kcal. This is a rule of thumb, and real changes slow down over time.","Protein is 1.6 g per kg of body weight. Weight above a BMI of 30 does not count.","Fat provides 30% of the energy. Carbohydrate provides what protein and fat leave.","The result is an estimate and not medical advice. It does not apply during pregnancy, while breastfeeding, or with an illness or eating disorder."],"warnings":[]}
```

**Rejected suggestion:** female, 160 cm, 55 kg, born 1980, `SEDENTARY`, lose 0.5 kg per week

```json
{"code":"VALIDATION_FAILED","message":"The request is not valid.","errors":[{"field":null,"message":"The result of 1070 kcal per day is below the limit of 1200 kcal for FEMALE. The highest weekly rate that stays within all limits is 0.38 kg."}]}
```

**`set_targets` with warnings:** `{"kcal": 1100, "effectiveFrom": "2027-01-15"}`, after the suggestion above was saved for today

```json
{"targets":{"effectiveFrom":"2027-01-15","kcal":1100,"protein":136,"carbs":271,"fat":78},"warnings":[{"code":"TARGETS_MISMATCH","message":"The kcal target does not fit the targets for protein, carbs and fat, so they cannot all be reached exactly. Check the values."},{"code":"LOW_ENERGY","message":"The kcal target is below 1200 kcal per day. So little energy should be planned with a doctor or dietitian."}],"day":{"date":"2026-12-30","timezone":"Europe/Berlin","updatedAt":"2026-12-30T09:48:59Z","kcal":{"consumed":0,"target":2330,"remaining":2330,"percent":0},"protein":{"consumed":0,"target":136,"remaining":136,"percent":0},"carbs":{"consumed":0,"target":271,"remaining":271,"percent":0},"fat":{"consumed":0,"target":78,"remaining":78,"percent":0},"targetsSet":true,"entryCount":0,"estimatedCount":0}}
```

**`get_targets`**

```json
{"current":{"effectiveFrom":"2026-12-30","kcal":2330,"protein":136,"carbs":271,"fat":78},"upcoming":[{"effectiveFrom":"2027-01-15","kcal":1100,"protein":136,"carbs":271,"fat":78}],"history":[{"effectiveFrom":"2026-12-30","kcal":2330,"protein":136,"carbs":271,"fat":78}]}
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`, changed tests listed above |
| 2 | pass | `SuggestionRulesTests.calculatesReviewedExamples` |
| 3 | pass | `SuggestionRulesTests.rejectsTooLowResultWithHighestRate`, `SuggestTargetsTests.explainsRejection`, Inspector |
| 4 | pass | `SuggestionRulesTests.limitsHeight`, `limitsWeight`, `limitsAge`, `limitsWeeklyRate`, `limitsLosingAtLowBmi`, `limitForMenIs1500` |
| 5 | pass | `SuggestionRulesTests.everySuggestionIsConsistentAndWithinLimits`: steps of 10 cm, 9 kg and 9 years, with every sex, activity and goal, and three rates each. It also checks that a rate named in a rejection works, that 0.01 kg more does not, and that no suggestion causes a warning when saved. |
| 6 | pass | `SuggestTargetsTests.changesNothingInAnyTable` compares all rows of all tables. The clock stands still and the token was used before, so `last_used_at` of the token does not change either. |
| 7 | pass | `PlanTargetsTests.changeOnWednesdayKeepsDaysBefore` |
| 8 | pass | `PlanTargetsTests.acceptsStartDate`, `rejectsStartDate`, `omittedValuesComeFromTargetsOfThatDay`, `putReplacesUpcomingTargetsCompletely`, `upcomingTargetsStayWhenTodayChanges` |
| 9 | pass | `PlanTargetsTests.warnsAboutLowEnergy`, `warnsAboutMismatch`, `rejectsLessThan800Kcal`, each for MCP and REST |
| 10 | pass | `PlanTargetsTests.historyWithoutTargets`, `historyWithOnlyUpcomingTargets`, `historyWithCurrentUpcomingAndPastTargets`, `historyHasAtMost100Targets`. Every test compares the text of MCP and REST. |
| 11 | pass | `PlanTargetsTests.deletesUpcomingTargets`, `deletesNoCurrentPastOrUnknownTargets`, `rejectsInvalidDateToDelete`, `PermissionTests` |
| 12 | pass | `PlanTargetsTests.everythingWorksWithoutTargets`, `oneValueIsEnoughForTargetsSet`, `removedTargetsAreNotSet` |
| 13 | pass | `SuggestTargetsTests`, `PlanTargetsTests`, `ToolInputTests`, `ToolListTests` |
| 14 | pass | `McpLogHygieneTests.suggestionsLeaveNoDataInLog`. The log of the Compose stack had none of the searched values either. |
| 15 | pass | the search finds nothing |

The stack, its volume and `.env` were removed. The built image `sammich-app` is still there.

## Deviations

1. **The limits of 1200 and 1500 kcal also reject `MAINTAIN` and `GAIN`.** The architecture lists the rule without a goal, but describes the message only for losing weight. For the other goals it says that targets cannot be suggested, and refers to a doctor or dietitian.
2. **The rounded result is compared with the limit**, as in the third example, where 1204.6 becomes 1200. A result of 1195 kcal therefore counts as 1200.
3. **The limit on the result is checked only if the input has no other error.** If the weekly rate is too high, the message names the highest rate by weight, for example "here 0.85 kg". That rate can then still be rejected because of the energy.
4. **`LOW_ENERGY` and `TARGETS_MISMATCH` look at the targets as saved**, so for `set_targets` they include values that were kept.
5. **The minimum of 800 kcal applies to values in the call.** `set_targets` keeps a lower value that was stored before this task, and then warns.
6. **An empty row counts as `current`** in the history, with its start date and four null values, as in `GET /targets`.
7. **`DELETE /targets/{date}` answers `VALIDATION_FAILED`** for text that is not a date and for dates outside of 2000 to 2099, as for `/days/{date}`.
8. **The error of the formula has a source that the architecture does not list:** [Frankenfield 2013](https://pubmed.ncbi.nlm.nih.gov/23631843/), 82% of the estimates within 10% of the measured value, 87% without and 75% with obesity. Only the abstract was read.
9. **The factors for the energy of protein, carbs and fat are also in `TargetRules`**, because they belong to the warning there. All others of the suggestion are only in `SuggestionRules`.
10. The assumptions about weight change are also shown for `MAINTAIN`. The architecture lists them without a condition.

## Open problems

**Results that could be harmful or misleading**

- **Underweight people get a suggestion for `MAINTAIN` without a warning**, down to the smallest allowed weight. Only `LOSE` is blocked. A warning would need a new code.
- **`LOSE` is allowed just above a BMI of 18.5**, although the goal then leads to underweight. The server does not know a target weight or how long the targets apply.
- **`GAIN` has no limit in kg.** With 300 kg, 1.5 kg per week are allowed. It is also allowed with obesity.
- **The server cannot detect pregnancy, breastfeeding, illness or eating disorders.** It only says that the result does not apply. Protein of 1.6 g per kg can be wrong with kidney disease, for example.
- **The activity level has the largest influence and is a matter of judgement.** One level changes the maintenance energy by 0.2 times the resting energy, so by 360 kcal in the example.
- **Suggestions do not adjust.** Weight changes make them outdated, and nothing reminds the user until milestone 7.
- **Direct settings have only the limit of 800 kcal.** Very high values and unusual macros are accepted, with at most the warning about the mismatch.

**Others**

- **Upcoming targets copy omitted values when they are saved.** A later change of today's targets does not reach them. This follows from the contract, but can surprise.
- **Changing only kcal usually leads to `TARGETS_MISMATCH`** if all four values were set, because the others stay.
- **The server cannot enforce the agreement of the user.** Whether Claude asks for missing inputs, shows the assumptions and waits before `set_targets` has to be checked in task 012.
- **Body data stays in the conversation with Claude.** The server neither stores nor logs it.
