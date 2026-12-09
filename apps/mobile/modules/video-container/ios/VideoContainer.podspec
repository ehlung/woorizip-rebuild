Pod::Spec.new do |s|
  s.name           = 'VideoContainer'
  s.version        = '0.1.0'
  s.summary        = 'iOS 녹화본(mov)을 다시 인코딩하지 않고 mp4로 옮긴다'
  s.description    = 'expo-camera가 iOS에서 mov로 저장한 녹화본을 AVFoundation 패스스루 내보내기로 mp4에 담는다(docs/plans/app.md PR 2).'
  s.license        = 'UNLICENSED'
  s.author         = 'woorizip'
  s.homepage       = 'https://github.com/ehlung/woorizip-rebuild'
  s.platforms      = {
    :ios => '16.4'
  }
  s.swift_version  = '5.9'
  s.source         = { git: '' }
  s.static_framework = true

  s.dependency 'ExpoModulesCore'

  s.source_files = '**/*.{h,m,swift}'
  s.pod_target_xcconfig = {
    'DEFINES_MODULE' => 'YES',
    'SWIFT_COMPILATION_MODE' => 'wholemodule'
  }
end
