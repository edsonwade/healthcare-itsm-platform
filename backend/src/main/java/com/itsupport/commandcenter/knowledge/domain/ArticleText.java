package com.itsupport.commandcenter.knowledge.domain;

/** The text of an article (Doc §3.13): the title is required, everything else is optional. */
public record ArticleText(String title, String summary, String problem, String symptoms, String rootCause,
        String technicalEnvironment, String troubleshootingSteps, String solution, String workaround) {
}
