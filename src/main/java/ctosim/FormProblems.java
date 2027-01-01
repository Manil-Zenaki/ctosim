package ctosim;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The problems of one form met during a run, as the sections of the run report: for each, the row,
 * the expression at fault, the values that show it and what to change (spec 10, Amendments 1, 3, 6
 * and 10).
 */
final class FormProblems {

    private static final String INDENT = "    ";
    private static final String PROTECTION = INDENT + "protection, ";

    private final FormExpressions expressions;
    private final int n;
    private final Set<String> inventedFiles;
    private final Attachments attachments;
    private final Map<String, List<BlockingNote>> blockingNotes;
    private final Map<String, Integer> rows = new HashMap<>();
    private final Map<String, Integer> rowsByName = new HashMap<>();
    private final Set<String> calculated = new HashSet<>();
    private final Map<String, List<FormError>> errors;
    private final Map<String, List<EmptyChoiceList>> empty;
    private final Map<String, List<LostAnswer>> lost;
    private final Map<String, List<UnsatisfiedConstraint>> unsatisfied;
    private final Map<String, List<Repair>> repaired;

    /** {@code n}: the submissions of the run; {@code inventedFiles}: its fictitious attachments, without extension. */
    FormProblems(LoadedForm form, FieldCatalog catalog, List<Submission> submissions, int n,
                 Set<String> inventedFiles) {
        this.attachments = form.attachments();
        this.expressions = form.expressions();
        this.n = n;
        this.inventedFiles = inventedFiles;
        for (FieldInfo f : catalog.fields()) {
            rows.putIfAbsent(f.xpath(), f.row());
            rowsByName.putIfAbsent(f.name(), f.row());
            if (expressions.of(f.xpath()).containsKey("calculation")) {
                calculated.add(f.name());
            }
        }
        errors = byField(submissions, Submission::formErrors, FormError::path);
        empty = byField(submissions, Submission::emptyChoiceLists, EmptyChoiceList::path);
        lost = byField(submissions, Submission::lostAnswers, LostAnswer::path);
        blockingNotes = byField(submissions, Submission::blockingNotes, BlockingNote::path);
        unsatisfied = byField(submissions, Submission::unsatisfiedConstraints, UnsatisfiedConstraint::path);
        repaired = byField(submissions, Submission::repairs, Repair::blockerPath);
    }

    /** Records by path without repeat indices, in the order of their first one. */
    private static <T> Map<String, List<T>> byField(List<Submission> submissions, Function<Submission, List<T>> records,
                                                    Function<T, String> path) {
        Map<String, List<T>> result = new LinkedHashMap<>();
        for (Submission s : submissions) {
            for (T record : records.apply(s)) {
                result.computeIfAbsent(path.apply(record).replaceAll("\\[\\d+]", ""), k -> new ArrayList<>()).add(record);
            }
        }
        return result;
    }

    // --- Names, for what the run prints -------------------------------------------------

    List<String> erroneous() {
        return errors.values().stream().map(r -> r.get(0).field()).toList();
    }

    List<String> withoutChoice() {
        return empty.values().stream().map(r -> r.get(0).field()).toList();
    }

    List<String> erased() {
        return lost.values().stream().map(r -> r.get(0).field()).toList();
    }

    List<String> stopping() {
        return blockingNotes.values().stream().map(r -> r.get(0).field()).toList();
    }

    List<String> impossible() {
        return unsatisfied.values().stream().map(r -> r.get(0).field()).toList();
    }

    // --- Sections -----------------------------------------------------------------------

    /** Every section, each title after {@code prefix}. */
    List<String> all(String prefix) {
        List<String> all = new ArrayList<>();
        for (List<String> section : List.of(blocking(), choices(), notes(), risks(), hidden(), blanks(), filters(), conditions(),
                constraints(), repairs())) {
            section.forEach(line -> all.add(line.startsWith(" ") ? line : prefix + line));
        }
        return all;
    }

    /** Whether the run met a problem; what is only at risk does not count (Amendment 14). */
    boolean any() {
        return !(errors.isEmpty() && empty.isEmpty() && lost.isEmpty() && blockingNotes.isEmpty()
                && unsatisfied.isEmpty() && repaired.isEmpty());
    }

    /** The questions and repeats that would not follow a correction (Amendment 14). */
    List<String> risks() {
        List<String> section = new ArrayList<>();
        List<FormExpressions.Risk> risks = expressions.risks();
        List<FormExpressions.Moving> moving = new ArrayList<>(expressions.moving());
        if (!risks.isEmpty() || !moving.isEmpty()) {
            section.add("ANSWERS THAT DO NOT FOLLOW A CORRECTION: " + (risks.size() + moving.size()));
        }
        for (FormExpressions.Risk risk : risks) {
            while (!moving.isEmpty() && expressions.place(moving.get(0).path()) < expressions.place(risk.path())) {
                moving(section, moving.remove(0));
            }
            String name = risk.path().substring(risk.path().lastIndexOf('/') + 1);
            section.add(title(name, risk.path()) + (risk.repeat() ? ": its extra instances stay when the count goes down"
                    : ": filled in once from other answers, and can be changed"));
            section.add(INDENT + (risk.repeat() ? "repeat count: " : "calculation: ") + risk.expression());
            section.add(INDENT + "depends on: " + risk.dependsOn().stream()
                    .map(q -> q.substring(q.lastIndexOf('/') + 1) + row(rows.get(q))).collect(Collectors.joining("; ")));
            if (risk.repeat()) {
                section.add(PROTECTION + "relevance of the repeat: index() <= " + risk.term());
                section.add(advice("when an enumerator lowers the count, the extra instances of " + name + " are still "
                        + "displayed, stay in the data and are counted by sum() and join(); write this relevance on the "
                        + "begin repeat row itself, not on a group inside, since count() would still count them"
                        + (expressions.of(risk.path()).containsKey("relevance")
                        ? "; the repeat already has a relevance: add this condition to it with and" : "")));
            } else {
                section.add(PROTECTION + "read only: yes");
                section.add(advice("if " + name + " must always agree with these answers, make it read only; if the "
                        + "enumerator must be able to change it, keep it and add a read-only question or a calculate with "
                        + "the same calculation, so that a difference can be seen"));
            }
        }
        moving.forEach(repeat -> moving(section, repeat));
        return lines(section);
    }

    /** The entry of a repeat whose instances change subject (Amendment 18). */
    private void moving(List<String> section, FormExpressions.Moving repeat) {
        section.add(title(name(repeat.path()), repeat.path())
                + ": its answers move to another choice when a choice is unticked");
        for (FormExpressions.Moving.Use use : repeat.uses()) {
            section.add(INDENT + use.name() + " of " + name(use.path()) + row(rows.get(use.path())) + ": " + use.expression());
        }
        section.add(INDENT + "depends on: " + repeat.dependsOn().stream().map(q -> name(q) + row(rows.get(q)))
                .collect(Collectors.joining("; ")));
        section.add(PROTECTION + "inside the repeat: a group around all its questions with relevance selected(${"
                + name(repeat.dependsOn().get(0)) + "}, <code of the instance>)");
        section.add(advice("repeat over all the choices of the list, ticked or not, with an instance code that depends on "
                + "index() only, and hide the questions of the choices that are not ticked with this group; each "
                + "instance of " + name(repeat.path()) + " then keeps its choice when another one is unticked. Do not write "
                + "this relevance on the begin repeat row: the instances after a hidden one would never be made, and their "
                + "questions never asked. count() of the repeat then counts all the choices, ticked or not"));
    }

    /** The repeats that may stop at a hidden instance (Amendment 19). */
    List<String> hidden() {
        List<String> section = new ArrayList<>();
        List<FormExpressions.Hidden> hidden = expressions.hidden();
        if (!hidden.isEmpty()) {
            section.add("REPEAT INSTANCES THAT MAY NEVER BE ASKED: " + hidden.size());
        }
        for (FormExpressions.Hidden repeat : hidden) {
            section.add(title(name(repeat.path()), repeat.path()) + ": the instances after a hidden one are never asked");
            section.add(INDENT + "relevance: " + repeat.relevance());
            section.add(PROTECTION + "inside the repeat: a group around all its questions with this relevance");
            section.add(advice("SurveyCTO makes the instances one after the other and stops at the first one that is hidden, "
                    + "without any message: move this relevance from the begin repeat row to a group inside "
                    + name(repeat.path()) + "; count() of the repeat then counts the hidden instances too"));
        }
        return lines(section);
    }

    private static String name(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** The choice filters on a column that does not exist (Amendment 17). */
    List<String> filters() {
        List<String> section = new ArrayList<>();
        List<FormExpressions.UnknownColumns> found = expressions.unknownColumns();
        if (!found.isEmpty()) {
            section.add("CHOICE FILTERS ON AN UNKNOWN COLUMN: " + found.size());
        }
        for (FormExpressions.UnknownColumns question : found) {
            section.add(title(name(question.path()), question.path()) + ": " + String.join(", ", question.columns())
                    + " cannot be used in a filter and is always blank");
            section.add(INDENT + "choice filter: " + question.filter());
            List<String> advice = new ArrayList<>();
            if (question.columns().contains("value")) {
                advice.add("copy the values into another column of the choices sheet, such as code, and filter on that "
                        + "column instead of value");
            }
            List<String> others = question.columns().stream().filter(column -> !column.equals("value")).toList();
            if (!others.isEmpty()) {
                advice.add("add the column " + String.join(", ", others) + " to the choices sheet, filled in for this "
                        + "list, or correct its name in the filter");
            }
            section.add(advice(String.join("; ", advice)));
        }
        return lines(section);
    }

    /** The four sections on what the form accepts and that does not do what it says (Amendment 21). */
    List<String> conditions() {
        List<String> section = new ArrayList<>();
        FormConditions conditions = expressions.conditions();
        if (!conditions.never().isEmpty()) {
            section.add("QUESTIONS THAT CAN NEVER BE DISPLAYED: " + conditions.never().size());
        }
        for (FormConditions.Never element : conditions.never()) {
            section.add(title(name(element.path()), element.path()) + ": its relevance is never true");
            section.add(INDENT + "relevance: " + element.relevance());
            List<String> advice = new ArrayList<>();
            for (FormConditions.Missing missing : element.missing()) {
                section.add(INDENT + "no choice " + missing.value() + " in " + place(missing.question()) + ": its choices are "
                        + String.join(", ", missing.choices().subList(0, Math.min(10, missing.choices().size())))
                        + (missing.choices().size() > 10 ? ", ..." : ""));
                if (missing.instead() != null) {
                    advice.add(missing.value() + " is the label of a choice, whose value is " + missing.instead()
                            + ": use " + missing.instead() + " instead");
                }
            }
            advice.add("correct the value, or the question, in the relevance, or add the missing choice to the list");
            section.add(advice(String.join("; ", advice)));
        }

        if (!conditions.shared().isEmpty()) {
            section.add("CHOICES THAT SHARE A VALUE: " + conditions.shared().size());
        }
        for (FormConditions.Shared list : conditions.shared()) {
            List<String> questions = list.questions().stream().limit(5).map(this::place).collect(Collectors.toList());
            if (list.questions().size() > 5) {
                questions.add("and " + (list.questions().size() - 5) + " more");
            }
            section.add("  " + list.list() + ", used by " + String.join("; ", questions));
            boolean different = false;
            boolean repeated = false;
            for (Map.Entry<String, List<String>> value : list.labels().entrySet()) {
                List<String> labels = value.getValue();
                boolean same = new HashSet<>(labels).size() == 1;
                section.add(INDENT + "value " + value.getKey() + ": " + (same ? labels.get(0) + " (" + labels.size() + " times)"
                        : String.join(" | ", labels)));
                repeated |= new HashSet<>(labels).size() < labels.size();
                different |= !same;
            }
            List<String> advice = new ArrayList<>();
            if (different) {
                advice.add("answers with the same value cannot be told apart in the data: give each choice its own value");
            }
            if (repeated) {
                advice.add("a choice written several times is displayed several times: remove the extra rows from the choices "
                        + "sheet, or give the two lists different names");
            }
            section.add(advice(String.join("; ", advice)));
        }

        if (!conditions.later().isEmpty()) {
            section.add("RELEVANCES THAT DEPEND ON A LATER QUESTION: " + conditions.later().size());
        }
        for (FormConditions.Later element : conditions.later()) {
            section.add(title(name(element.path()), element.path()) + ": decided by an answer that is given after it");
            section.add(INDENT + "relevance: " + element.relevance());
            section.add(dependsOn(element.questions()));
            section.add(advice("the enumerator passes " + name(element.path()) + " before the answer is known: move it after "
                    + "the questions that it depends on, or correct the relevance"));
        }

        if (!conditions.single().isEmpty()) {
            section.add("CONDITIONS THAT EXPECT A SINGLE TICKED CHOICE: " + conditions.single().size());
        }
        for (FormConditions.Single element : conditions.single()) {
            section.add(title(name(element.path()), element.path()) + ": compares a select_multiple question with one value");
            section.add(INDENT + "relevance: " + element.relevance());
            section.add(dependsOn(element.questions()));
            element.instead().forEach((written, selected) -> section.add(INDENT + "instead of " + written + ": " + selected));
            section.add(advice("as soon as another choice is ticked too, a comparison with = is false and one with != is true: "
                    + "use selected(), or keep the comparison if this choice must be the only one ticked and this is what "
                    + "you want"));
        }
        return lines(section);
    }

    private String place(String path) {
        return name(path) + row(rows.get(path));
    }

    private String dependsOn(List<String> questions) {
        return INDENT + "depends on: " + questions.stream().map(this::place).collect(Collectors.joining("; "));
    }

    /** What the form always leaves blank without a word (Amendment 16). */
    List<String> blanks() {
        List<String> section = new ArrayList<>();
        List<FormExpressions.Blank> blanks = expressions.blanks();
        if (!blanks.isEmpty()) {
            section.add("WHAT ALWAYS STAYS BLANK: " + blanks.size());
        }
        for (FormExpressions.Blank blank : blanks) {
            String title = title(blank.path().substring(blank.path().lastIndexOf('/') + 1), blank.path());
            if (blank.appearance() != null) {
                section.add(title + ": never displayed, so the enumerator never answers it");
                section.add(INDENT + "appearance: " + blank.appearance());
                section.add(advice("remove background from the appearance to ask the question, or replace it with a "
                        + "calculate that takes the date and time of the interview, such as "
                        + "once(format-date-time(now(), '%Y-%m-%d %H:%M'))"));
            } else {
                section.add(title + ": refers to one instance with brackets, which gives a blank");
                blank.expressions().forEach((name, expression) -> section.add(INDENT + name + ": " + expression));
                section.add(advice("use indexed-repeat() to take the value of one instance: indexed-repeat(${field}, "
                        + "${repeat}, number of the instance)"));
            }
        }
        return lines(section);
    }

    List<String> blocking() {
        List<String> section = new ArrayList<>();
        if (!errors.isEmpty()) {
            section.add("FORM ERRORS (an enumerator would be blocked): " + errors.size());
        }
        errors.forEach((path, records) -> {
            FormError first = records.get(0);
            section.add(title(first.field(), path) + ": " + first.message());
            section.add(INDENT + submissions(records.stream().map(FormError::submission).toList()));
            expressions.of(path).forEach((name, text) -> section.add(INDENT + name + ": " + text));
            section.add(advice(errorAdvice(first)));
        });
        return lines(section);
    }

    private static String errorAdvice(FormError error) {
        if (error.message().contains("field is repeated")) {
            return "an expression of " + error.field() + " uses a field of a repeat that has several values there; choose one "
                    + "with indexed-repeat(), or use all of them with join(), sum(), count-if() or a similar function";
        }
        return "the engine cannot evaluate an expression of " + error.field() + "; look in it for what the message says "
                + "(a misspelt function or field, a wrong number or type of arguments, a pattern that is not valid)";
    }

    /** The two sections on the choices of select questions. */
    List<String> choices() {
        List<String> section = new ArrayList<>();
        if (!empty.isEmpty()) {
            section.add("QUESTIONS WITHOUT ANY CHOICE: " + empty.size());
        }
        empty.forEach((path, records) -> {
            EmptyChoiceList shown = records.stream().filter(EmptyChoiceList::required).findFirst().orElse(records.get(0));
            section.add(title(shown.field(), path) + (shown.required() ? ": required, an enumerator would be blocked"
                    : ": not required, left blank"));
            section.add(INDENT + submissions(records.stream().map(EmptyChoiceList::submission).toList()));
            optional(section, "choice filter: ", shown.choiceFilter());
            optional(section, "search: ", shown.search());
            optional(section, "in submission " + shown.submission() + ": ", pairs(shown.references()));
            section.add(advice(emptyAdvice(shown)));
            if (shown.required() && !shown.references().isEmpty() && !shown.references().containsValue("")) {
                String names = " for every value of " + String.join(", ", shown.references().keySet());
                if (!shown.search().isEmpty()) {
                    String file = expressions.choices(path).searchArguments().get(0);
                    section.add(PROTECTION + "attached file: at least one row of " + unquoted(file) + names);
                } else if (!shown.choiceFilter().isEmpty()) {
                    section.add(PROTECTION + "choices sheet: at least one choice" + names);
                }
            }
        });
        if (!lost.isEmpty()) {
            section.add("ANSWERS ERASED BY THE FORM: " + lost.size());
        }
        lost.forEach((path, records) -> {
            LostAnswer shown = records.stream().min(java.util.Comparator.comparing(LostAnswer::cause)).orElseThrow();
            String value = shown.lost().get(0);
            section.add(title(shown.field(), path) + ": " + value + " is not always offered");
            for (LostAnswer.Cause cause : LostAnswer.Cause.values()) {
                List<Integer> numbers = records.stream().filter(r -> r.cause() == cause).map(LostAnswer::submission).toList();
                if (!numbers.isEmpty()) {
                    section.add(INDENT + switch (cause) {
                        case ERASED -> "erased when the form is finalised, in ";
                        case PREFILLED -> "pre-filled but not offered, in ";
                        case ORDER -> "may be erased, depending on the order of calculations, in ";
                        case RETURN -> "kept although no longer offered (erased if the enumerator comes back), in ";
                    } + submissions(numbers));
                }
            }
            optional(section, "choice filter: ", shown.choiceFilter());
            optional(section, "search: ", shown.search());
            String values = pairs(shown.references());
            section.add(INDENT + "in submission " + shown.submission() + ", answer " + shown.answer()
                    + (values.isEmpty() ? "" : ": " + values));
            optional(section, "choice " + value + ": ", pairs(shown.choice()));
            optional(section, "choices read again by: ", shown.readers().stream()
                    .map(name -> name + row(rowsByName.get(name))).collect(Collectors.joining("; ")));
            Set<LostAnswer.Cause> causes = records.stream().map(LostAnswer::cause).collect(Collectors.toSet());
            String test = causes.contains(LostAnswer.Cause.RETURN) ? expressions.searchTest(path, ".") : "";
            List<String> ambiguous = test.isEmpty() ? List.of() : ambiguous(path);
            section.add(advice(lostAdvice(shown, value) + (test.isEmpty() ? ""
                    : "; making " + shown.field() + " required is not enough, because the old answer is still there")
                    + (!ambiguous.isEmpty() ? "; there is no constraint to copy, because pulldata() reads only the first row of "
                    + "a code and would refuse good answers when a code has several values"
                    : !test.isEmpty() && inventedFiles.contains(file(path)) ? "; before using the constraint, check in the real "
                    + "file that each code has one value only" : "")));
            shown.choice().forEach((column, cell) -> {
                if (cell.isEmpty()) {
                    section.add(PROTECTION + "choices sheet: fill in column " + column + " of choice " + value);
                }
            });
            if (!causes.equals(Set.of(LostAnswer.Cause.ORDER)) && !expressions.alwaysRequired(path)) {
                section.add(PROTECTION + "required: yes");
            }
            section.addAll(ambiguous);
            if (!test.isEmpty() && ambiguous.isEmpty()) {
                String present = expressions.constraint(path).strip();
                section.add(PROTECTION + "constraint: " + (present.isEmpty() ? test : "(" + present + ") and (" + test + ")"));
                String answer = "${" + shown.field() + "}";
                String check = shown.field() + "_check";
                section.add(PROTECTION + "or a blocking note: calculate " + check + " with calculation if("
                        + expressions.searchTest(path, answer) + ", 1, 0), then a note with required yes and relevance "
                        + answer + " != '' and ${" + check + "} = 0");
            }
        });
        return lines(section);
    }

    /** The required notes still shown at the end (Amendment 13). */
    List<String> notes() {
        List<String> section = new ArrayList<>();
        if (!blockingNotes.isEmpty()) {
            section.add("NOTES THAT BLOCK THE FORM: " + blockingNotes.size());
        }
        blockingNotes.forEach((path, records) -> {
            BlockingNote first = records.get(0);
            section.add(title(first.field(), path) + ": required and still shown at the end, the form cannot be finalised");
            section.add(INDENT + submissions(records.stream().map(BlockingNote::submission).toList()));
            optional(section, "relevance: ", first.relevance());
            optional(section, "in submission " + first.submission() + ": ", pairs(first.references()));
            section.add(advice(first.relevance().isEmpty() && first.references().isEmpty()
                    ? first.field() + " is always shown and required, so nobody can go past it: a note must not be required "
                    + "unless a relevance shows it only when something is wrong"
                    : "nothing if " + first.field() + " is a check that enumerators can meet by correcting earlier answers "
                    + "(the \"repairs\" setting makes ctosim correct them too); otherwise correct its relevance, or do not "
                    + "make it required, because the enumerator is stuck there"));
        });
        return lines(section);
    }

    /** For each column that decides the choices of a search(), what shows that a code goes with several values. */
    private List<String> ambiguous(String path) {
        List<String> args = expressions.choices(path).searchArguments();
        List<String> columns = args.size() == 6 ? List.of(args.get(2), args.get(4)) : List.of(args.get(2));
        List<String> lines = new ArrayList<>();
        if (!literal(args.get(0)) || !columns.stream().allMatch(FormProblems::literal) || inventedFiles.contains(file(path))) {
            return lines;
        }
        Attachments.Table table = attachments.table(file(path));
        String key = expressions.searchKey(path);
        for (String column : table == null ? List.<String>of() : columns) {
            int from = table.header().indexOf(key);
            int to = table.header().indexOf(unquoted(column));
            if (from < 0 || to < 0) {
                continue;
            }
            Map<String, Set<String>> values = new LinkedHashMap<>();
            for (List<String> row : table.rows()) {
                String code = from < row.size() ? row.get(from) : "";
                if (!code.isEmpty()) {
                    values.computeIfAbsent(code, k -> new java.util.LinkedHashSet<>()).add(to < row.size() ? row.get(to) : "");
                }
            }
            values.entrySet().stream().filter(e -> e.getValue().size() > 1).findFirst().ifPresent(e ->
                    lines.add(PROTECTION + "attached file: give each " + key + " one value of " + unquoted(column) + " only; "
                            + e.getKey() + " has " + e.getValue().stream().limit(2).map(FormProblems::shown)
                            .collect(Collectors.joining(", "))));
        }
        return lines;
    }

    /** The name of the file that the search() of a question reads, without its extension. */
    private String file(String path) {
        return unquoted(expressions.choices(path).searchArguments().get(0)).replaceAll("\\.csv$", "");
    }

    private static boolean literal(String argument) {
        return argument.matches("(?s)'[^']*'|\"[^\"]*\"");
    }

    private static String unquoted(String argument) {
        return literal(argument) ? argument.substring(1, argument.length() - 1) : argument;
    }

    private String emptyAdvice(EmptyChoiceList shown) {
        String blank = blank(shown.references());
        String cause = !origin(shown.references()).isEmpty()
                ? blank + " there, so nothing is left to choose in " + shown.field() + "; " + origin(shown.references())
                : !blank.isEmpty()
                ? blank + " there, so nothing is left to choose in " + shown.field() + "; "
                + filled(shown.references()) + ", or skip " + shown.field() + " when there is no value (relevance)"
                : shown.references().isEmpty()
                ? "nothing is ever left to choose in " + shown.field() + "; correct this condition or its choice list"
                : "no row of the choices of " + shown.field() + " goes with these values" + (shown.required()
                ? ", so the form cannot be finalised with them" : "") + "; add the missing rows, correct the "
                + "condition, or skip the question for these values (relevance)";
        return cause + invented();
    }

    /** Whether the choices of the question come from an attached file. */
    private boolean attached(String path) {
        FormExpressions.Choices choices = expressions.choices(path);
        return choices != null && !choices.search().isEmpty();
    }

    private String invented() {
        return !inventedFiles.isEmpty() ? "; the invented content of the fictitious attached files may also be the cause, so check "
                + "with the real files first" : "";
    }

    private String constraintAdvice(UnsatisfiedConstraint first) {
        String start = "no answer to " + first.field() + " was found that meets this constraint";
        if (first.references().isEmpty()) {
            return start + "; correct the constraint";
        }
        String blank = blank(first.references());
        if (!origin(first.references()).isEmpty()) {
            return start + ": " + blank + " there; " + origin(first.references());
        }
        return blank.isEmpty() ? start + " with these values; correct it, or add a constraint to the earlier questions so that "
                + "they cannot take such values"
                : start + ": " + blank + " there; " + filled(first.references()) + ", skip " + first.field() + " when there is no value (relevance), or allow for a blank in the constraint";
    }

    /** How the fields without a value can get one: a question is answered, a computed field has a source. */
    private String filled(Map<String, String> values) {
        List<String> blank = values.entrySet().stream().filter(e -> e.getValue().isEmpty()).map(Map.Entry::getKey).toList();
        List<String> computed = blank.stream().filter(calculated::contains).toList();
        List<String> asked = blank.stream().filter(name -> !calculated.contains(name)).toList();
        List<String> ways = new ArrayList<>();
        if (!asked.isEmpty()) {
            ways.add("make " + String.join(", ", asked) + " required if that was forgotten");
        }
        if (!computed.isEmpty()) {
            ways.add("check why the calculation of " + String.join(", ", computed) + " gives nothing");
        }
        return String.join(", ", ways);
    }

    /** What to correct first, when fields are blank because of another problem of this report; else empty. */
    private String origin(Map<String, String> values) {
        List<String> names = values.entrySet().stream().filter(e -> e.getValue().isEmpty()).map(Map.Entry::getKey)
                .filter(name -> impossible().contains(name) || withoutChoice().contains(name) || erroneous().contains(name)
                        || erased().contains(name)).toList();
        return names.isEmpty() ? "" : "correct first the problem of " + String.join(", ", names) + " given in this report";
    }

    /** "a (row 3), b (row 4) are blank" for the fields without a value; empty when all have one. */
    private String blank(Map<String, String> values) {
        List<String> names = values.entrySet().stream().filter(e -> e.getValue().isEmpty())
                .map(e -> rowsByName.containsKey(e.getKey()) ? e.getKey() + " (row " + rowsByName.get(e.getKey()) + ")" : e.getKey())
                .toList();
        return names.isEmpty() ? "" : String.join(", ", names) + (names.size() == 1 ? " is blank" : " are blank");
    }

    private String lostAdvice(LostAnswer shown, String value) {
        FormExpressions.Choices choices = expressions.choices(shown.path().replaceAll("\\[\\d+]", ""));
        String advice = causeAdvice(shown, value, choices != null && choices.listed().contains(value));
        return choices == null || !choices.moving() ? advice : advice + "; this filter changes by itself, since it calls now(), "
                + "today(), duration(), random() or uuid(), and SurveyCTO makes its list again each time the question is "
                + "displayed and when the form is finalised: keep the value in a calculate with once(), and use that field in the "
                + "filter";
    }

    private String causeAdvice(LostAnswer shown, String value, boolean listed) {
        String field = shown.field();
        boolean required = expressions.alwaysRequired(shown.path().replaceAll("\\[\\d+]", ""));
        List<String> blanks = shown.choice().entrySet().stream().filter(e -> e.getValue().isEmpty())
                .map(Map.Entry::getKey).toList();
        boolean search = !shown.search().isEmpty();
        if (shown.choice().isEmpty() && !search && !listed) {
            return "the choice list of " + field + " has no choice " + value
                    + ": add it, or correct the default or the calculation that gives this value"
                    + (shown.cause() == LostAnswer.Cause.PREFILLED ? invented() : "");
        }
        String filled = blanks.isEmpty() ? "" : "; choice " + value + " has a blank cell in column "
                + String.join(", ", blanks) + " of the choices sheet: fill it like the other rows if it was forgotten";
        return switch (shown.cause()) {
            case RETURN -> "the answer to " + field + " no longer goes with the fields that its search() uses, and nobody "
                    + "is told: ask " + field + " after these fields, and add a check that blocks the end of the form when "
                    + "they do not match, or tell enumerators to go through the next questions again after a change" + invented();
            case PREFILLED -> "the default or the calculation of " + field + " gives a value that is not selected because "
                    + (search ? "its search() does not find it" : "its filter leaves it out") + ": correct this value or the "
                    + (search ? "search() call" + invented() : "filter" + filled);
            case ORDER -> "the filter of " + field + " must keep a choice once it is the answer" + filled
                    + "; otherwise change the filter so that it does not depend on this answer or on fields calculated from it";
            case ERASED -> "the filter of " + field + " leaves out this answer at the end of the form" + filled
                    + (blanks.isEmpty() ? ": ask " : "; otherwise ask ") + field + " after the fields that its filter uses"
                    + (required ? "; it is required, so the enumerator is sent back to it and nothing is lost in silence"
                    : ", and make it required so that the enumerator is sent back to it instead of losing the answer")
                    + " (they cannot finalise the form when the filter then leaves nothing to choose)";
        };
    }

    List<String> constraints() {
        List<String> section = new ArrayList<>();
        if (!unsatisfied.isEmpty()) {
            section.add("Unsatisfied constraints: " + unsatisfied.size());
        }
        unsatisfied.forEach((path, records) -> {
            UnsatisfiedConstraint first = records.get(0);
            section.add(title(first.field(), path) + ": " + first.constraint());
            section.add(INDENT + submissions(records.stream().map(UnsatisfiedConstraint::submission).toList()));
            optional(section, "in submission " + first.submission() + ": ", pairs(first.references()));
            section.add(advice(constraintAdvice(first) + (expressions.integer(path)
                    ? "; at most 9 digits can be typed in an integer question: use the type text, with the appearance "
                    + "numbers, for longer numbers such as phone numbers" : "") + (attached(path) ? invented() : "")));
        });
        return lines(section);
    }

    List<String> repairs() {
        List<String> section = new ArrayList<>();
        if (!repaired.isEmpty()) {
            section.add("Repaired blocks: " + repaired.size());
        }
        repaired.forEach((path, records) -> {
            String blocker = records.get(0).blocker();
            section.add(title(blocker, path));
            section.add(INDENT + submissions(records.stream().map(Repair::submission).toList()));
            Map<String, List<Repair>> byField = records.stream().collect(Collectors.groupingBy(
                    r -> r.path().replaceAll("\\[\\d+]", ""), LinkedHashMap::new, Collectors.toList()));
            for (List<Repair> changes : byField.values()) {
                Repair first = changes.get(0);
                section.add(INDENT + first.field() + " changed in "
                        + changes.stream().map(Repair::submission).distinct().count() + " submissions; in submission "
                        + first.submission() + ": " + shown(first.before()) + " -> " + shown(first.after()));
            }
            optional(section, "constraint: ", expressions.constraint(path).strip());
            section.add(advice("nothing if " + (expressions.constraint(path).isBlank() ? "" : "the constraint of ")
                    + blocker + " is a check that enumerators can meet by "
                    + "correcting earlier answers; make sure that its message tells them which ones, or add constraints "
                    + "to these questions so that the error is seen at once"));
        });
        return lines(section);
    }

    // --- Lines ----------------------------------------------------------------------------

    private String title(String field, String path) {
        return "  " + field + row(rows.get(path));
    }

    private static String row(Integer row) {
        return row == null ? "" : ", row " + row;
    }

    private String submissions(Collection<Integer> records) {
        SortedSet<Integer> numbers = new TreeSet<>(records);
        return "submissions (" + numbers.size() + " of " + n + "): " + list(numbers);
    }

    /** Submission numbers in order, the first twenty then ", ..." (spec 10, Amendment 1). */
    static String list(SortedSet<Integer> numbers) {
        return numbers.stream().limit(20).map(String::valueOf).collect(Collectors.joining(", "))
                + (numbers.size() > 20 ? ", ..." : "");
    }

    private static void optional(List<String> section, String label, String text) {
        if (!text.isEmpty()) {
            section.add(INDENT + label + text);
        }
    }

    private static String advice(String text) {
        return INDENT + "to correct: " + text;
    }

    private static String pairs(Map<String, String> values) {
        return values.entrySet().stream().map(e -> e.getKey() + " = " + shown(e.getValue()))
                .collect(Collectors.joining("; "));
    }

    private static String shown(String value) {
        return value.isEmpty() ? "(blank)" : value;
    }

    private static List<String> lines(List<String> section) {
        section.replaceAll(line -> line.replaceAll("\\R", " "));
        return section;
    }
}
