package ir.hanzodev1375.ghostide.codeeditors.dependencychecker;

public record DependencyMatch(
    String group,
    String name,
    String version,
    int versionLine,
    int versionStart,
    int versionEnd,
    int fullStart,
    int fullEnd) {

  public String coordinates() {
    return group + "/" + name;
  }
}
