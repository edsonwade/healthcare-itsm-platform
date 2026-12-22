package com.itsupport.commandcenter.resolution.domain;

/** The text of a resolution: the summary is required, root cause and solution are optional. */
public record ResolutionText(String summary, String rootCause, String solution) {
}
