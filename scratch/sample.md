# Sample spec for the reading bar

Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore et dolore magna aliqua. Ut enim ad minim veniam, quis nostrud exercitation ullamco laboris nisi ut aliquip ex ea commodo consequat. Duis aute irure dolor in reprehenderit in voluptate velit esse cillum dolore eu fugiat nulla pariatur.

## Requirements

1. The text column has a fixed width, set from the bar.
2. Font size and family are set from the bar. See [the design](../docs/superpowers/specs/2026-12-02-markdown-reading-bar-design.md).

Inline `code` stays monospace.

```kotlin
fun aVeryLongLineOfCodeThatShouldScrollInsideTheColumnInsteadOfWideningIt(first: String, second: String, third: String, fourth: String): String = first + second + third + fourth
```

| Column one | Column two | Column three | Column four | Column five | Column six | Column seven | Column eight |
|------------|------------|--------------|-------------|-------------|------------|--------------|--------------|
| a fairly long cell value | another fairly long cell value | and one more long value | value | value | value | value | the last value in the row |

## Mermaid

```mermaid
flowchart LR
    Spec[Write spec] --> Read[Read it rendered] --> Agent[Send to agent]
    Read -->|needs work| Spec
```

## PlantUML

```plantuml
@startuml
Author -> IDE: write spec
IDE -> Author: rendered view
Author -> Agent: send spec
@enduml
```

## More text

Sed ut perspiciatis unde omnis iste natus error sit voluptatem accusantium doloremque laudantium, totam rem aperiam, eaque ipsa quae ab illo inventore veritatis et quasi architecto beatae vitae dicta sunt explicabo.

Nemo enim ipsam voluptatem quia voluptas sit aspernatur aut odit aut fugit, sed quia consequuntur magni dolores eos qui ratione voluptatem sequi nesciunt.
