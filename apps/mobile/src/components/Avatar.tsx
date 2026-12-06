import { Image, type ImageSourcePropType, View } from 'react-native';
import { useTheme } from '../theme/ScreenSizeProvider';
import { AppText } from './AppText';

/** 이번 주 질문에 대한 그 사람의 상태. none은 테두리 없이 얼굴만 보인다 */
export type AvatarStatus = 'answered' | 'analyzing' | 'pending' | 'none';

type Props = {
  nickname: string;
  /** 답변 영상의 한 장면이나 프로필 사진. 없으면 별명의 첫 글자를 보여 준다 */
  image?: ImageSourcePropType;
  status?: AvatarStatus;
  /** 기본은 단계의 얼굴 동그라미 크기 */
  size?: number;
};

const statusLabel: Record<AvatarStatus, string> = {
  answered: '답변함',
  analyzing: 'AI 정리 중',
  pending: '아직',
  none: '',
};

/**
 * 가족 얼굴 동그라미("이번 주 얼굴들"). 답한 사람은 강조색 테두리, AI가 정리하는 중이면 옅은 강조색, 아직이면 회색
 * 테두리이고 얼굴을 흐리게 한다. 색만으로 구분하지 않도록 화면 읽기 프로그램에는 상태를 말로 알린다.
 */
export function Avatar({ nickname, image, status = 'none', size }: Props) {
  const theme = useTheme();
  const diameter = size ?? theme.size.control.avatar;
  const ring = {
    answered: theme.color.status.answered,
    analyzing: theme.color.status.analyzing,
    pending: theme.color.status.pending,
    none: 'transparent',
  }[status];
  const label = statusLabel[status] ? `${nickname}, ${statusLabel[status]}` : nickname;

  return (
    <View
      accessible
      accessibilityLabel={label}
      style={{
        width: diameter,
        height: diameter,
        borderRadius: theme.radius.full,
        borderWidth: theme.stroke.ring,
        borderColor: ring,
        padding: theme.stroke.ring,
      }}
    >
      <View
        style={{
          flex: 1,
          borderRadius: theme.radius.full,
          overflow: 'hidden',
          backgroundColor: theme.color.background.subtle,
          alignItems: 'center',
          justifyContent: 'center',
          opacity: status === 'pending' ? 0.55 : 1,
        }}
      >
        {image ? (
          <Image source={image} accessibilityIgnoresInvertColors style={{ width: '100%', height: '100%' }} />
        ) : (
          <AppText weight="bold">{nickname.slice(0, 1)}</AppText>
        )}
      </View>
    </View>
  );
}
