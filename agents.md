# AGENTS.md

## Project Overview
This project is a Minecraft Meteor Client addon built
using Java, Fabric, Gradle and the official Meteor Addon
Template.

## Development Rules
- Inspect the existing project before making changes.
- Read the Gradle configuration to determine dependency
  versions.
- Use APIs compatible with the installed Minecraft and
  Meteor versions.
- Never invent classes, methods, fields, events or
  settings.
- Verify API usage against dependency sources or
  official repositories.
- Do not change dependency versions without explicit
  permission.
- Preserve existing functionality and unrelated code.

## Meteor Client
- Follow existing Meteor module and event conventions.
- Register new modules in the addon's entrypoint.
- Use Meteor's native settings system for configurable
  options.
- Handle module activation and deactivation correctly.
- Handle null player and world references when necessary.
- Prefer Meteor events over mixins when possible.

## Code Quality
- Write clean, readable and maintainable Java code.
- Avoid unnecessary abstractions and dependencies.
- Avoid expensive operations on every tick or render
  event.
- Clean up temporary state when a module is disabled.
- Keep package names and naming conventions consistent.

## Build and Testing
- Use the project's Gradle wrapper.
- Run the build task after code changes.
- Fix compilation errors before marking a task complete.
- Never claim that runtime testing passed unless it
  was performed.
- Explain any remaining errors or limitations.

## Workflow
- Make focused changes based on the user's request.
- Ask before major architectural changes.
- Summarize modified files and build results.
- Communicate with the user in Turkish.
- Keep source code identifiers and comments in English.

## Quest Management

- Read quests.md before starting development.
- Treat quests.md as the project feature roadmap.
- Do not implement unrelated quests without permission.
- Never duplicate existing Meteor or addon functionality.
- Mark quests as completed only after verification.
- Update quests.md when implementation status changes.

## References
- https://github.com/MeteorDevelopment/meteor-client
- https://github.com/MeteorDevelopment/meteor-addon-template
- https://docs.fabricmc.net/