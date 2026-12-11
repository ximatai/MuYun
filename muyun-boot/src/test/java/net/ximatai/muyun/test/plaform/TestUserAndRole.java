package net.ximatai.muyun.test.plaform;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.common.mapper.TypeRef;
import jakarta.inject.Inject;
import net.ximatai.muyun.core.config.MuYunConfig;
import net.ximatai.muyun.database.core.IDatabaseOperations;
import net.ximatai.muyun.platform.PlatformConst;
import net.ximatai.muyun.platform.controller.AuthorizationController;
import net.ximatai.muyun.test.testcontainers.PostgresTestResource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.wildfly.common.Assert.assertFalse;
import static org.wildfly.common.Assert.assertTrue;

@QuarkusTest
@QuarkusTestResource(value = PostgresTestResource.class)
public class TestUserAndRole {

    @Inject
    MuYunConfig config;

    @Inject
    IDatabaseOperations<String> db;

    @Inject
    AuthorizationController authorizationController;

    String base = PlatformConst.BASE_PATH;

    @Test
    @DisplayName("用户和角色管理综合测试（创建用户并设置用户信息；创建角色并分配给用户；验证已分配人员不允许删除角色；撤销角色分配并删除角色；设置多个角色给用户）")
    void test() {
        String userID = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of(
                "v_name", "测试xx",
                "dict_user_gender", "0"
            ))
            .when()
            .post("/api%s/userinfo/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        // 设置用户
        given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of(
                "v_username", "test_1",
                "v_password", "pw123456",
                "v_password2", "pw123456"
            ))
            .when()
            .post("/api%s/userinfo/setUser/%s".formatted(base, userID))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        String roleID = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of(
                "v_name", "测试"
            ))
            .when()
            .post("/api%s/role/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        given()
            .header("userID", config.superUserId())
            .get("/api%s/role/assign/%s/to/%s".formatted(base, roleID, userID))
            .then()
            .statusCode(200)
            .extract();

        List<String> roles = given()
            .header("userID", config.superUserId())
            .get("/api%s/userinfo/roles/%s".formatted(base, userID))
            .then()
            .statusCode(200)
            .extract()
            .as(new TypeRef<>() {
                }
            );

        assertTrue(roles.contains(roleID));

        // 已分配人员不允许删除
        given()
            .header("userID", config.superUserId())
            .get("/api%s/role/delete/%s".formatted(base, roleID))
            .then()
            .statusCode(500);

        given()
            .header("userID", config.superUserId())
            .get("/api%s/role/revoke/%s/to/%s".formatted(base, roleID, userID))
            .then()
            .statusCode(200)
            .extract();

        given()
            .header("userID", config.superUserId())
            .get("/api%s/role/delete/%s".formatted(base, roleID))
            .then()
            .statusCode(200);

        List<String> roles2 = given()
            .header("userID", config.superUserId())
            .get("/api%s/userinfo/roles/%s".formatted(base, userID))
            .then()
            .statusCode(200)
            .extract()
            .as(new TypeRef<>() {
                }
            );

        assertFalse(roles2.contains(roleID));

        String role1 = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of(
                "v_name", "测试"
            ))
            .when()
            .post("/api%s/role/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        String role2 = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of(
                "v_name", "测试"
            ))
            .when()
            .post("/api%s/role/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        String count = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(List.of(role1, role2))
            .post("/api%s/userinfo/setRoles/%s".formatted(base, userID))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        Assertions.assertEquals("2", count);

        List<String> roles3 = given()
            .header("userID", config.superUserId())
            .get("/api%s/userinfo/roles/%s".formatted(base, userID))
            .then()
            .statusCode(200)
            .extract()
            .as(new TypeRef<>() {
                }
            );

        Assertions.assertTrue(roles3.contains(role1));
        Assertions.assertTrue(roles3.contains(role2));
    }

    @Test
    @DisplayName("非超级管理员分配和撤销角色测试")
    void testNonSuperUserCanAssignAndRevokeRole() {
        Map<String, Object> roleModule = db.row("select v_table from platform.app_module where v_alias = ?", "role");
        Assertions.assertEquals("platform.auth_role", roleModule.get("v_table"));

        String operatorUserID = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of(
                "v_name", "操作员",
                "dict_user_gender", "0"
            ))
            .when()
            .post("/api%s/userinfo/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        String targetUserID = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of(
                "v_name", "目标用户",
                "dict_user_gender", "0"
            ))
            .when()
            .post("/api%s/userinfo/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        String operatorRoleID = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of("v_name", "角色管理员"))
            .when()
            .post("/api%s/role/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        String targetRoleID = given()
            .header("userID", config.superUserId())
            .contentType("application/json")
            .body(Map.of("v_name", "目标角色"))
            .when()
            .post("/api%s/role/create".formatted(base))
            .then()
            .statusCode(200)
            .extract()
            .asString();

        List<Map<String, Object>> actions = db.query("""
            select app_module_action.id
            from platform.app_module_action
                     join platform.app_module on app_module_action.id_at_app_module = app_module.id
            where app_module.v_alias = 'role'
              and app_module_action.v_alias in ('assign', 'revoke')
            """);
        Assertions.assertEquals(2, actions.size());
        for (Map<String, Object> action : actions) {
            authorizationController.grant(operatorRoleID, action.get("id").toString());
        }

        given()
            .header("userID", config.superUserId())
            .get("/api%s/role/assign/%s/to/%s".formatted(base, operatorRoleID, operatorUserID))
            .then()
            .statusCode(200);

        String assignResult = given()
            .header("userID", operatorUserID)
            .get("/api%s/role/assign/%s/to/%s".formatted(base, targetRoleID, targetUserID))
            .then()
            .statusCode(200)
            .extract()
            .asString();
        assertFalse(assignResult.isBlank());

        List<String> assignedRoles = given()
            .header("userID", config.superUserId())
            .get("/api%s/userinfo/roles/%s".formatted(base, targetUserID))
            .then()
            .statusCode(200)
            .extract()
            .as(new TypeRef<>() {
            });
        assertTrue(assignedRoles.contains(targetRoleID));

        given()
            .header("userID", operatorUserID)
            .get("/api%s/role/revoke/%s/to/%s".formatted(base, targetRoleID, targetUserID))
            .then()
            .statusCode(200);

        List<String> remainingRoles = given()
            .header("userID", config.superUserId())
            .get("/api%s/userinfo/roles/%s".formatted(base, targetUserID))
            .then()
            .statusCode(200)
            .extract()
            .as(new TypeRef<>() {
            });
        assertFalse(remainingRoles.contains(targetRoleID));

        String notFoundBody = given()
            .header("userID", operatorUserID)
            .get("/api%s/role/assign/%s/to/%s".formatted(base, "non-existent-role-id", targetUserID))
            .then()
            .statusCode(500)
            .extract()
            .asString();
        assertTrue(notFoundBody.contains("请求的数据不存在"));
    }

}
