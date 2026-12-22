package com.itsupport.commandcenter.resolution.application.command;

import java.util.UUID;

/** Corrects the text of a resolution by recording a new row that supersedes it. */
public record CorrectResolutionCommand(UUID resolutionId, String summary, String rootCause, String solution) {
}
