# Component notices

- **Gradle wrapper:** The wrapper JAR and launcher scripts are distributed with
  the [Gradle license and notices](gradle/wrapper/LICENSE). The included 8.9
  wrapper JAR has SHA-256
  `498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17`.
  See [Gradle’s published checksums](https://gradle.org/release-checksums/#8.9)
  for the wrapper and the Gradle distribution.
- **Solar calculations:** References for the offline algorithm are listed in
  `SunSchedule.java` and the independent check data sources in
  `qa/SunScheduleTest.java`. See [NOAA’s calculation notes](https://gml.noaa.gov/grad/solcalc/calcdetails.html)
  and the [rise/set method from the Almanac for Computers](https://edwilliams.org/sunrise_sunset_algorithm.htm).
- **Clock numerals:** `DigitStyles.java` contains the finished numeral paths
  used by the renderer. Building the application requires no external fonts,
  reference pictures, or font generation tools. No font binary is bundled.

The Gradle license applies to the Gradle components. This file does not
assign a license to the application code or artwork.
