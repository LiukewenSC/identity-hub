<template>
  <div>
    <AdminPageHeader
      title="通知源"
      description="管理邮件、短信通知源，以及用户通知和系统通知的默认配置。"
    />
    <NotificationSourceView />
  </div>
</template>

<script setup>
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import NotificationSourceView from '../components/NotificationSourceView.vue'
</script>
