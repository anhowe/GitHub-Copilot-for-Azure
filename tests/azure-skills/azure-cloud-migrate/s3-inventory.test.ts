import { spawnSync, type SpawnSyncReturns } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { beforeAll, describe, expect, test } from "vitest";

const scriptsDirectory = fileURLToPath(new URL(
  "../../../plugins/azure-skills/skills/azure-cloud-migrate/references/services/storage/scripts/",
  import.meta.url,
));
const fixturesDirectory = fileURLToPath(new URL(
  "../../../evals/azure-skills/azure-cloud-migrate/fixture/s3-to-blob/",
  import.meta.url,
));

const sections = [
  "## S3 calls by API",
  "## SDKs",
  "## Abstraction",
  "## Buckets",
  "## Signals",
  "## Tests",
  "## Out of scope",
];

interface SpotCheck {
  section: string;
  label: string;
  file: string;
  text: string;
}

const spotChecks: Record<"dotnet" | "java" | "python", SpotCheck[]> = {
  dotnet: [
    { section: "S3 calls by API", label: "CreateBucket", file: "S3SyncDir/S3SDK/S3Bucket.cs", text: "PutBucketAsync(" },
    { section: "SDKs", label: "packages", file: "S3SyncDir/S3SyncDir.csproj", text: "AWSSDK.S3" },
  ],
  java: [
    { section: "S3 calls by API", label: "PutObject", file: "S3SyncDir/src/main/java/s3app/s3syncdir/App.java", text: "s3Client.putObject(" },
    { section: "SDKs", label: "packages", file: "pom.xml", text: "<artifactId>s3</artifactId>" },
  ],
  python: [
    { section: "S3 calls by API", label: "PutObject", file: "TestTargetS3APIs/s3_object_validation/put_object_validator.py", text: "put_object(" },
    { section: "SDKs", label: "packages", file: "requirements.txt", text: "boto3" },
  ],
};
const fixtures = Object.keys(spotChecks) as (keyof typeof spotChecks)[];

const isWindows = process.platform === "win32";
const bashExecutable = isWindows
  ? path.join(process.env.ProgramFiles ?? "C:\\Program Files", "Git", "bin", "bash.exe")
  : "bash";

function isAvailable(command: string, args: string[]): boolean {
  const result = spawnSync(command, args, { encoding: "utf8" });
  return !result.error && result.status === 0;
}

const bashAvailable = isAvailable(bashExecutable, ["--version"]);
const pwshAvailable = isAvailable("pwsh", ["-NoProfile", "-NonInteractive", "-Command", "exit 0"]);

function toBashPath(value: string): string {
  return isWindows
    ? value.replace(/^([A-Za-z]):/, (_, drive: string) => `/${drive.toLowerCase()}`).replaceAll("\\", "/")
    : value;
}

function runBash(root: string): SpawnSyncReturns<string> {
  return spawnSync(bashExecutable, [toBashPath(path.join(scriptsDirectory, "s3-inventory.sh")), root], {
    cwd: fixturesDirectory,
    encoding: "utf8",
  });
}

function runPowerShell(root: string): SpawnSyncReturns<string> {
  return spawnSync("pwsh", [
    "-NoProfile",
    "-NonInteractive",
    "-File",
    path.join(scriptsDirectory, "s3-inventory.ps1"),
    "-Root",
    root,
  ], { cwd: fixturesDirectory, encoding: "utf8" });
}

function outputOf(result: SpawnSyncReturns<string> | undefined): string {
  return (result?.stdout ?? "").replaceAll("\r\n", "\n");
}

function headings(result: SpawnSyncReturns<string> | undefined): string[] {
  return outputOf(result).split("\n").filter(line => line.startsWith("## "));
}

/** Returns the finding lines listed under "## section" and "### label". */
function findings(result: SpawnSyncReturns<string> | undefined, section: string, label: string): string[] {
  const found: string[] = [];
  let currentSection = "";
  let currentLabel = "";
  for (const line of outputOf(result).split("\n")) {
    if (line.startsWith("## ")) {
      currentSection = line.slice(3);
    } else if (line.startsWith("### ")) {
      currentLabel = line.slice(4);
    } else if (line.startsWith("- ") && currentSection === section && currentLabel === label) {
      found.push(line);
    }
  }
  return found;
}

/** Builds the finding expected for the first line of a fixture file that contains the text. */
function expectedFinding(fixture: string, file: string, text: string): string {
  const lines = fs.readFileSync(path.join(fixturesDirectory, fixture, file), "utf8").split("\n");
  const index = lines.findIndex(line => line.includes(text));
  return `- ${file}:${index + 1}: ${lines[index].trim()}`;
}

/** Lists every file and folder with its size and modification time. */
function snapshot(directory: string): string {
  return fs.readdirSync(directory, { recursive: true, withFileTypes: true })
    .map(entry => {
      const entryPath = path.join(entry.parentPath, entry.name);
      const stats = fs.lstatSync(entryPath);
      return `${path.relative(directory, entryPath)}\t${stats.size}\t${stats.mtimeMs}`;
    })
    .sort()
    .join("\n");
}

describe.each(fixtures)("s3-inventory on the %s fixture", fixture => {
  let bash: SpawnSyncReturns<string> | undefined;
  let powershell: SpawnSyncReturns<string> | undefined;
  let before = "";
  let after = "";

  beforeAll(() => {
    before = snapshot(fixturesDirectory);
    if (bashAvailable) {
      bash = runBash(fixture);
    }
    if (pwshAvailable) {
      powershell = runPowerShell(fixture);
    }
    after = snapshot(fixturesDirectory);
  }, 10 * 60 * 1000);

  test.skipIf(!bashAvailable)("bash exits 0 and prints every section in order", () => {
    expect(bash?.stderr).toBe("");
    expect(bash?.status).toBe(0);
    expect(headings(bash)).toEqual(sections);
  });

  test.skipIf(!pwshAvailable)("PowerShell exits 0 and prints every section in order", () => {
    expect(powershell?.stderr).toBe("");
    expect(powershell?.status).toBe(0);
    expect(headings(powershell)).toEqual(sections);
  });

  test.skipIf(!bashAvailable || !pwshAvailable)("bash and PowerShell print identical output", () => {
    expect(outputOf(powershell)).toBe(outputOf(bash));
  });

  test.skipIf(!bashAvailable && !pwshAvailable).each(spotChecks[fixture])(
    "lists $text from $file under $section / $label",
    ({ section, label, file, text }) => {
      const expected = expectedFinding(fixture, file, text);
      for (const result of [bash, powershell].filter(run => run !== undefined)) {
        expect(findings(result, section, label)).toContain(expected);
      }
    },
  );

  test("leaves the scanned tree unchanged", () => {
    expect(after).toBe(before);
  });
});

describe("s3-inventory with a root folder that doesn't exist", () => {
  test.skipIf(!bashAvailable)("bash exits 2", () => {
    const result = runBash("no-such-folder");
    expect(result.status).toBe(2);
    expect(result.stdout).toBe("");
    expect(result.stderr).toContain("root folder not found");
  });

  test.skipIf(!pwshAvailable)("PowerShell exits 2", () => {
    const result = runPowerShell("no-such-folder");
    expect(result.status).toBe(2);
    expect(result.stdout).toBe("");
    expect(result.stderr).toContain("root folder not found");
  });
});
