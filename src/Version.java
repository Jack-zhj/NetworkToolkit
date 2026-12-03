/** 全局版本常量，所有位置统一引用，避免版本标识漂移。 */
final class Version {
    static final String NUMBER = "5.0.8";
    static final String USER_AGENT = "NetworkToolkit/" + NUMBER;

    private Version() {
    }
}
