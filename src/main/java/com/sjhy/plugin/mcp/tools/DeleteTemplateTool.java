package com.sjhy.plugin.mcp.tools;

import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.Template;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.AbstractMcpTool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP 工具：删除模板
 * <p>
 * 从指定模板分组内删除一个模板（允许删到空组），删除后立即生效并落盘。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public class DeleteTemplateTool extends AbstractMcpTool {

    @Override
    public String getName() {
        return "delete_template";
    }

    @Override
    public String getDescription() {
        return "从指定模板分组内删除一个模板。"
                + "分组与模板必须存在（可用 list_templates / get_template 查询）。";
    }

    @Override
    public Map<String, Object> getInputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("templateGroup", stringProp("模板分组名（必填，可用 list_templates 查询）"));
        properties.put("name", stringProp("要删除的模板名（必填）"));
        return schema(properties, list("templateGroup", "name"));
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("templateGroup", stringProp("模板分组名"));
        properties.put("name", stringProp("被删除的模板名"));
        properties.put("templateCount", intProp("删除后组内模板数量"));
        properties.put("templates", stringArrayProp("删除后组内剩余模板名"));
        TemplateWriteSupport.putSavedProps(properties);
        return schema(properties, list("templateGroup", "name", "templateCount", "templates", "saved"));
    }

    @Override
    public Object call(Map<String, Object> args) {
        String groupName = TemplateWriteSupport.requireNonBlankArg(args, "templateGroup");
        String name = TemplateWriteSupport.requireNonBlankArg(args, "name");
        return TemplateWriteSupport.write(() -> deleteTemplate(groupName, name));
    }

    /**
     * 删除模板（EDT 上执行）
     *
     * @param groupName 分组名
     * @param name      模板名
     * @return 结果
     */
    private Map<String, Object> deleteTemplate(String groupName, String name) {
        SettingsStorageDTO storage = TemplateWriteSupport.storage();
        TemplateGroup group = TemplateWriteSupport.requireGroup(storage, groupName);
        TemplateWriteSupport.requireTemplate(group, groupName, name);
        List<Template> newList = TemplateWriteSupport.copyGroupList(group);
        for (int i = 0; i < newList.size(); i++) {
            Template template = newList.get(i);
            if (template != null && name.equals(template.getName())) {
                newList.remove(i);
                break;
            }
        }
        group.setElementList(newList);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templateGroup", groupName);
        result.put("name", name);
        result.put("templateCount", newList.size());
        result.put("templates", TemplateWriteSupport.templateNames(group));
        return result;
    }
}
