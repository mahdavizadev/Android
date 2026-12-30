package com.mcqbooks.study.data.exam

/** How the exam list is grouped. */

enum class ExamStatus(val label: String) { IN_PROGRESS("In progress"), NOT_STARTED("Not started"), DONE("Done") }

fun statusOf(exam: Exam): ExamStatus = when {
    exam.submittedAt != null -> ExamStatus.DONE
    exam.answers.isNotEmpty() -> ExamStatus.IN_PROGRESS
    else -> ExamStatus.NOT_STARTED
}

/** جامع: an imported ready-made exam, or any exam with more than one subject. */
fun isComprehensive(exam: Exam, subjectOf: (String) -> String?): Boolean =
    exam.readyMade || exam.ids.mapNotNull(subjectOf).distinct().size > 1
