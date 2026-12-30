package ${package};

/** 需要外部服务的测试守卫：激活 -Pexternal 却缺少环境变量时快速失败，而不是悄悄跳过。 */
final class ExternalRequired {

    private ExternalRequired() {
    }

    /** 环境变量缺失或为空白时抛 {@code IllegalStateException}，提示设置它或去掉 -Pexternal。 */
    static void assertEnvPresent(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Tests tagged needs-external need " + name + "; set it or run without -Pexternal");
        }
    }
}

