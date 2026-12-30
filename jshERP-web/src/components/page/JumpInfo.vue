<template>
  <a-modal
    :title="title"
    :width="modalWidth"
    :visible="visible"
    :confirmLoading="confirmLoading"
    :maskClosable="true"
    :footer="null"
    @cancel="visible = false"
    style="top:15%;height: 70%;overflow-y: hidden">
    <div>
      <a-form layout="inline">
        <a-row :gutter="24">
          <a-col :span="24" style="padding: 24px">
            当前系统访问正常。
          </a-col>
        </a-row>
      </a-form>
    </div>
  </a-modal>
</template>

<script>
export default {
  name: "JumpInfo",
  data () {
    return {
      title: "系统提示",
      modalWidth: 500,
      visible: false,
      confirmLoading: false,
    }
  },
  methods: {
    handleShow: function () {
      this.visible = false
    }
  }
}
</script>
<style scoped>
</style>